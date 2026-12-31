package dev.rotalexdev.anything.preview.engine.coverage

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class CoverageRegistryTest {
    private fun registry(): CoverageRegistry = coverageRegistry {
        library("android-framework", "api-35") {
            tag("LinearLayout") {
                attribute("orientation") {
                    enumValue("vertical")
                    enumValue("horizontal")
                }
                attribute("gravity")
            }
            tag("TextView") {
                attribute("text")
            }
        }
        library("material3", "1.3.1") {
            function("androidx.compose.material3.ButtonKt", "Button") {
                parameter("onClick")
                parameter("modifier")
            }
        }
    }

    // Registry-mechanics fixture: explicitly declared external so levels
    // above L0 can count. Self-reference rejection is tested separately.
    private fun evidence(entryId: String, level: FidelityLevel, passed: Boolean = true): OracleEvidence =
        OracleEvidence(
            entryId = entryId,
            level = level,
            passed = passed,
            testId = "corpus:test",
            oracleId = "external-fixture-oracle",
            oracleKind = OracleKind.EXTERNAL,
        )

    @Test
    fun `denominator counts every declared entry`() {
        val registry = registry()
        // 2 tags + 2 attrs + 2 enum values + 1 attr + 1 function + 2 params.
        assertEquals(10, registry.denominator.size)
        assertEquals(2, registry.denominator.byKind(SurfaceKind.XML_TAG).size)
        assertEquals(2, registry.denominator.byKind(SurfaceKind.COMPOSE_PARAMETER).size)
    }

    @Test
    fun `claim without passing evidence is rejected`() {
        val registry = registry()
        val failing = evidence("xml-tag:LinearLayout", FidelityLevel.L1_LAYOUT, passed = false)
        val result = registry.claim("xml-tag:LinearLayout", FidelityLevel.L1_LAYOUT, failing)
        assertFalse(result.isAccepted)
        assertFalse(registry.isCovered("xml-tag:LinearLayout", FidelityLevel.L1_LAYOUT))
    }

    @Test
    fun `claim for entry outside denominator is rejected`() {
        val registry = registry()
        val result = registry.claim(
            "xml-tag:CustomView",
            FidelityLevel.L0_PARSE,
            evidence("xml-tag:CustomView", FidelityLevel.L0_PARSE),
        )
        assertFalse(result.isAccepted)
        assertTrue(
            (result as ClaimResult.Rejected).rejection is ClaimRejection.UnknownEntry,
        )
    }

    @Test
    fun `evidence for another entry cannot back a claim`() {
        val registry = registry()
        val result = registry.claim(
            "xml-tag:TextView",
            FidelityLevel.L1_LAYOUT,
            evidence("xml-tag:LinearLayout", FidelityLevel.L1_LAYOUT),
        )
        assertFalse(result.isAccepted)
        assertTrue(
            (result as ClaimResult.Rejected).rejection is ClaimRejection.EvidenceForOtherEntry,
        )
    }

    @Test
    fun `layout evidence subsumes parse but not paint`() {
        val registry = registry()
        registry.register(evidence("xml-tag:LinearLayout", FidelityLevel.L1_LAYOUT))
        assertTrue(registry.isCovered("xml-tag:LinearLayout", FidelityLevel.L0_PARSE))
        assertTrue(registry.isCovered("xml-tag:LinearLayout", FidelityLevel.L1_LAYOUT))
        assertFalse(registry.isCovered("xml-tag:LinearLayout", FidelityLevel.L2_PAINT))
        assertEquals(FidelityLevel.L1_LAYOUT, registry.provenLevel("xml-tag:LinearLayout"))
    }

    @Test
    fun `interaction evidence does not inflate paint coverage`() {
        val registry = registry()
        registry.register(evidence("xml-tag:TextView", FidelityLevel.L3_INTERACTION))
        assertTrue(registry.isCovered("xml-tag:TextView", FidelityLevel.L3_INTERACTION))
        assertTrue(registry.isCovered("xml-tag:TextView", FidelityLevel.L0_PARSE))
        assertFalse(registry.isCovered("xml-tag:TextView", FidelityLevel.L1_LAYOUT))
        assertFalse(registry.isCovered("xml-tag:TextView", FidelityLevel.L2_PAINT))
    }

    @Test
    fun `failing evidence is kept and reported as failing`() {
        val registry = registry()
        registry.register(evidence("xml-tag:TextView", FidelityLevel.L2_PAINT, passed = false))
        assertTrue(registry.wasAttempted("xml-tag:TextView"))
        assertTrue(registry.isFailing("xml-tag:TextView", FidelityLevel.L2_PAINT))
        assertNull(registry.provenLevel("xml-tag:TextView"))
        val snapshot = registry.snapshot()
        assertEquals(1, snapshot.failures(FidelityLevel.L1_LAYOUT).size)
    }

    @Test
    fun `snapshot ratios carry counts and weighted axis`() {
        val registry = registry()
        registry.register(evidence("xml-tag:LinearLayout", FidelityLevel.L1_LAYOUT))
        registry.register(evidence("xml-tag:TextView", FidelityLevel.L1_LAYOUT))
        val weights = mapOf(
            "xml-tag:LinearLayout" to 0.5,
            "xml-tag:TextView" to 0.25,
        )
        val snapshot = registry.snapshot(weights)
        val ratio = snapshot.ratioAt(FidelityLevel.L1_LAYOUT)
        assertEquals(2, ratio.covered)
        assertEquals(10, ratio.total)
        assertEquals("20.0%", ratio.percent())
        // All weighted mass is covered even though raw coverage is 20%.
        assertEquals(1.0, ratio.weightedRatio, 1e-9)
        assertTrue(snapshot.weighted)
    }

    @Test
    fun `gaps are ordered by corpus weight`() {
        val registry = registry()
        val snapshot = registry.snapshot(
            mapOf(
                "xml-attribute:TextView/text" to 0.9,
                "xml-tag:TextView" to 0.1,
            ),
        )
        val gaps = snapshot.gaps(FidelityLevel.L1_LAYOUT, limit = 2)
        assertEquals("xml-attribute:TextView/text", gaps[0].entry.id)
        assertEquals("xml-tag:TextView", gaps[1].entry.id)
    }

    @Test
    fun `diff reports regressions separately from denominator growth`() {
        val before = registry()
        before.register(evidence("xml-tag:LinearLayout", FidelityLevel.L2_PAINT))
        val after = registry()
        after.register(evidence("xml-tag:LinearLayout", FidelityLevel.L1_LAYOUT))
        val diff = after.snapshot().diffAgainst(before.snapshot())
        assertTrue(diff.hasRegressions)
        assertEquals(1, diff.regressions.size)
        assertEquals(FidelityLevel.L2_PAINT, diff.regressions[0].from)
        assertEquals(FidelityLevel.L1_LAYOUT, diff.regressions[0].to)
        assertTrue(diff.denominatorDiff.isEmpty)
    }

    @Test
    fun `markdown report shows denominator and levels`() {
        val registry = registry()
        registry.register(evidence("xml-tag:LinearLayout", FidelityLevel.L1_LAYOUT))
        val markdown = CoverageReport.markdown(registry.snapshot())
        assertTrue(markdown.contains("10 harvested surface entries"), markdown)
        assertTrue(markdown.contains("L1 layout"), markdown)
        assertTrue(markdown.contains("android-framework api-35"), markdown)
        assertTrue(markdown.contains("material3 1.3.1"), markdown)
    }

    @Test
    fun `snapshot json round trips losslessly`() {
        val registry = registry()
        registry.register(
            evidence("xml-tag:LinearLayout", FidelityLevel.L2_PAINT).copy(
                metrics = mapOf("ssim" to 0.995),
                runId = "ci-123",
            ),
        )
        registry.register(evidence("xml-tag:TextView", FidelityLevel.L1_LAYOUT, passed = false))
        val snapshot = registry.snapshot(mapOf("xml-tag:LinearLayout" to 0.75))
        val restored = SnapshotJson.decode(SnapshotJson.encode(snapshot))
        assertEquals(snapshot.denominator, restored.denominator)
        assertEquals(
            snapshot.ratioAt(FidelityLevel.L2_PAINT).covered,
            restored.ratioAt(FidelityLevel.L2_PAINT).covered,
        )
        assertEquals(0.75, restored.perEntry.getValue("xml-tag:LinearLayout").weight, 1e-9)
        val restoredEvidence = restored.perEntry.getValue("xml-tag:LinearLayout").evidence.single()
        assertEquals(0.995, restoredEvidence.metrics.getValue("ssim"), 1e-9)
        assertEquals("ci-123", restoredEvidence.runId)
    }

    @Test
    fun `json parser rejects trailing garbage`() {
        val error = runCatching { JsonParser.parse("{} garbage") }.exceptionOrNull()
        assertTrue(error is JsonParseException, "expected JsonParseException, got $error")
    }

    @Test
    fun `json writer escapes strings`() {
        val json = jsonObject("k" to "a\"b\nç".json()).render()
        val parsed = JsonParser.parse(json).asObject("root")
        assertEquals("a\"b\nç", parsed.required("k").asString("k"))
    }

    @Test
    fun `self-reference evidence above L0 is observed, not counted`() {
        val registry = registry()
        val self = evidence("xml-tag:LinearLayout", FidelityLevel.L2_PAINT).copy(
            oracleId = "self-reference-xml",
            oracleKind = OracleKind.SELF_REFERENCE,
        )
        val claim = registry.claim("xml-tag:LinearLayout", FidelityLevel.L1_LAYOUT, self)
        assertFalse(claim.isAccepted)
        assertTrue(
            (claim as ClaimResult.Rejected).rejection is ClaimRejection.OracleNotExternal,
            claim.rejection.message,
        )
        registry.register(self)
        assertTrue(registry.isCovered("xml-tag:LinearLayout", FidelityLevel.L0_PARSE))
        assertFalse(registry.isCovered("xml-tag:LinearLayout", FidelityLevel.L1_LAYOUT))
        assertEquals(FidelityLevel.L0_PARSE, registry.provenLevel("xml-tag:LinearLayout"))
    }

    @Test
    fun `undeclared provenance defaults to self-reference and unproven is distinct`() {
        val registry = registry()
        assertEquals(FidelityLevel.UNPROVEN, registry.levelOrUnproven("xml-tag:TextView"))
        assertNull(registry.provenLevel("xml-tag:TextView"))
        val undeclared = OracleEvidence(
            entryId = "xml-tag:TextView",
            level = FidelityLevel.L1_LAYOUT,
            passed = true,
            testId = "corpus:test",
            oracleId = "some-renderer",
        )
        assertEquals(OracleKind.SELF_REFERENCE, undeclared.oracleKind)
        registry.register(undeclared)
        assertFalse(registry.isCovered("xml-tag:TextView", FidelityLevel.L1_LAYOUT))
        assertEquals(FidelityLevel.L0_PARSE, registry.levelOrUnproven("xml-tag:TextView"))
        assertEquals(6, registry.snapshot().byLevel().size)
        assertFalse(FidelityLevel.UNPROVEN in registry.snapshot().byLevel())
    }
}
