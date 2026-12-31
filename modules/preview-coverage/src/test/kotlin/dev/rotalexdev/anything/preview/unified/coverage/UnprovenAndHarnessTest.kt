package dev.rotalexdev.anything.preview.unified.coverage

import dev.rotalexdev.anything.preview.unified.ir.Bounds
import dev.rotalexdev.anything.preview.unified.spi.CoverageLevel as SpiCoverageLevel
import dev.rotalexdev.anything.preview.unified.spi.FrontendId
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class UnprovenAndHarnessTest {
    private val descriptor = coverage(FrontendId("xml")) {
        denominator(
            kind = DenominatorKind.CURATED,
            source = "test fixture tags",
            scope = "two tags; excludes everything else",
        )
        category("Layouts") { entries("LinearLayout", "TextView") }
    }

    private fun harness(
        oracleId: String = "paparazzi-layoutlib",
        kind: OracleKind = OracleKind.EXTERNAL,
        subjectId: String = "anything-preview-xml",
    ): ExternalOracleHarness = ExternalOracleHarness(oracleId, kind, subjectId, runId = "test-run")

    private fun boundsSample(deltaPx: Double): ExternalBoundsSample = ExternalBoundsSample(
        nodePath = "/LinearLayout",
        subject = Bounds(0.0, 0.0, 100.0 + deltaPx, 50.0),
        oracle = Bounds(0.0, 0.0, 100.0, 50.0),
    )

    @Test
    fun `unproven subsumes nothing and is subsumed by nothing`() {
        for (level in CoverageLevel.entries) {
            assertFalse(CoverageLevel.UNPROVEN.subsumes(level), "UNPROVEN subsumes $level")
            assertFalse(level.subsumes(CoverageLevel.UNPROVEN), "$level subsumes UNPROVEN")
        }
        assertEquals("UNPROVEN", CoverageLevel.UNPROVEN.code)
        assertEquals(CoverageLevel.UNPROVEN, CoverageLevel.parse("unproven"))
        assertEquals(6, CoverageLevel.provable.size)
        assertFalse(CoverageLevel.UNPROVEN in CoverageLevel.provable)
    }

    @Test
    fun `evidence cannot be minted at unproven`() {
        assertThrows(IllegalArgumentException::class.java) {
            OracleEvidence("TextView", CoverageLevel.UNPROVEN, true, "unit:x", "self-reference")
        }
    }

    @Test
    fun `no evidence means unproven, proven L0 means L0`() {
        val empty = CoverageReport.build(descriptor, emptyList())
        assertEquals(SpiCoverageLevel.UNPROVEN, descriptor.level)
        assertEquals(SpiCoverageLevel.UNPROVEN, empty.toSpiDescriptor().level)
        assertEquals(CoverageLevel.UNPROVEN, empty.resultFor("TextView")!!.levelOrUnproven)
        assertNull(empty.resultFor("TextView")!!.highestProven)
        assertFalse(empty.claim("TextView", CoverageLevel.UNPROVEN).isAccepted)

        val l0 = CoverageReport.build(
            descriptor,
            evidence {
                oracle("self-reference", OracleKind.SELF_REFERENCE) {
                    passAll(listOf("LinearLayout", "TextView"), CoverageLevel.L0_PARSE) { "unit:$it" }
                }
            },
        )
        assertEquals(SpiCoverageLevel.L0, l0.toSpiDescriptor().level)
        assertEquals(2, l0.provenCountAt(CoverageLevel.L0_PARSE))
        assertEquals(0, l0.provenCountAt(CoverageLevel.L1_LAYOUT))
    }

    @Test
    fun `external bounds within tolerance mint passing L1, outside mint failing`() {
        val pass = harness().boundsEvidence("LinearLayout", "corpus:login", listOf(boundsSample(1.0)))
        val passEvidence = (pass as HarnessResult.Minted).evidence
        assertTrue(passEvidence.passed)
        assertEquals(CoverageLevel.L1_LAYOUT, passEvidence.level)
        assertEquals(1.0, passEvidence.metrics["maxEdgeDeltaPx"])

        val fail = harness().boundsEvidence("LinearLayout", "corpus:login", listOf(boundsSample(3.0)))
        val failEvidence = (fail as HarnessResult.Minted).evidence
        assertFalse(failEvidence.passed)

        val report = CoverageReport.build(descriptor, listOf(passEvidence, failEvidence))
        assertEquals(1, report.provenCountAt(CoverageLevel.L1_LAYOUT))
        assertTrue(report.claim("LinearLayout", CoverageLevel.L1_LAYOUT).isAccepted)
        assertFalse(report.claim("TextView", CoverageLevel.L1_LAYOUT).isAccepted)
    }

    @Test
    fun `external pixels mint L2 only when ssim and ratio both pass`() {
        val ok = harness().pixelEvidence(
            "TextView",
            "corpus:text",
            ExternalPixelSample(width = 100, height = 100, differingPixels = 50, ssim = 0.99),
        )
        assertTrue((ok as HarnessResult.Minted).evidence.passed)

        val badRatio = harness().pixelEvidence(
            "TextView",
            "corpus:text",
            ExternalPixelSample(width = 100, height = 100, differingPixels = 500, ssim = 0.999),
        )
        assertFalse((badRatio as HarnessResult.Minted).evidence.passed)

        val badSsim = harness().pixelEvidence(
            "TextView",
            "corpus:text",
            ExternalPixelSample(width = 100, height = 100, differingPixels = 0, ssim = 0.90),
        )
        assertFalse((badSsim as HarnessResult.Minted).evidence.passed)
    }

    @Test
    fun `self-reference and golden oracles are rejected, never minted`() {
        for (kind in listOf(OracleKind.SELF_REFERENCE, OracleKind.GOLDEN_SNAPSHOT)) {
            val bounds = harness(kind = kind).boundsEvidence("TextView", "unit:x", listOf(boundsSample(0.0)))
            assertTrue(bounds is HarnessResult.Rejected, "$kind bounds minted evidence")
            assertTrue(
                (bounds as HarnessResult.Rejected).rejection is HarnessRejection.OracleNotExternal,
            )
            val pixels = harness(kind = kind).pixelEvidence(
                "TextView",
                "unit:x",
                ExternalPixelSample(10, 10, differingPixels = 0, ssim = 1.0),
            )
            assertTrue(pixels is HarnessResult.Rejected, "$kind pixels minted evidence")
        }
    }

    @Test
    fun `oracle declared external but identical to subject is rejected`() {
        val same = harness(oracleId = "Anything-Preview-XML", kind = OracleKind.EXTERNAL)
        val result = same.boundsEvidence("TextView", "unit:x", listOf(boundsSample(0.0)))
        assertTrue(result is HarnessResult.Rejected)
        assertTrue((result as HarnessResult.Rejected).rejection is HarnessRejection.OracleIsSubject)
    }

    @Test
    fun `empty bounds samples are rejected, not passed`() {
        val result = harness().boundsEvidence("TextView", "unit:x", emptyList())
        assertTrue(result is HarnessResult.Rejected)
        assertEquals(HarnessRejection.NoSamples, (result as HarnessResult.Rejected).rejection)
    }

    @Test
    fun `rendered levels exclude unproven row`() {
        val report = CoverageReport.build(descriptor, emptyList())
        assertFalse("| UNPROVEN" in report.toMarkdown(), report.toMarkdown())
        assertFalse("\"UNPROVEN\"" in report.toJson(), report.toJson())
        assertTrue("Not proven even at L0 (2)" in report.toMarkdown(), report.toMarkdown())
    }
}
