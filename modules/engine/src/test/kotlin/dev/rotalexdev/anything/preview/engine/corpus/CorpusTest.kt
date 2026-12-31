package dev.rotalexdev.anything.preview.engine.corpus

import dev.rotalexdev.anything.preview.engine.coverage.CoverageRegistry
import dev.rotalexdev.anything.preview.engine.coverage.FidelityLevel
import dev.rotalexdev.anything.preview.engine.coverage.LibraryRef
import dev.rotalexdev.anything.preview.engine.coverage.SurfaceDenominator
import dev.rotalexdev.anything.preview.engine.coverage.SurfaceEntry
import dev.rotalexdev.anything.preview.engine.coverage.SurfaceKind
import dev.rotalexdev.anything.preview.engine.oracle.SourceKind
import dev.rotalexdev.anything.preview.engine.oracle.SubjectRenderers
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class CorpusTest {
    @Test
    fun `builtin corpus has forty plus cases and validates`() {
        val corpus = BuiltinCorpus.corpus()
        assertTrue(corpus.size >= 40, "corpus size ${corpus.size}")
        assertTrue(corpus.byKind(SourceKind.XML).size >= 20)
        assertTrue(corpus.byKind(SourceKind.COMPOSE).size >= 20)
        assertEquals(emptyList<String>(), corpus.validate())
    }

    @Test
    fun `every builtin case parses and renders`() {
        val corpus = BuiltinCorpus.corpus()
        val failures = mutableListOf<String>()
        for (case in corpus.cases) {
            val frame = SubjectRenderers.forKind(case.kind).render(case.toRequest())
            if (!frame.succeeded) {
                failures += "${case.id}: ${frame.diagnostics}"
            }
        }
        assertTrue(failures.isEmpty(), failures.joinToString("\n"))
    }

    @Test
    fun `frequency miner counts tags attributes and components`() {
        val frequencies = FrequencyMiner.mine(BuiltinCorpus.corpus())
        assertTrue(frequencies.xmlTags["LinearLayout"] >= 10)
        assertTrue(frequencies.xmlTags["TextView"] >= 10)
        assertTrue(frequencies.xmlAttributes["LinearLayout/orientation"] >= 5)
        assertTrue(frequencies.composeComponents["Text"] >= 20)
        assertTrue(frequencies.composeComponents["Column"] >= 10)
        assertTrue(frequencies.composeModifiers["padding"] >= 10)
        val top = frequencies.xmlTags.top(3)
        assertEquals(3, top.size)
        assertTrue(top[0].second >= top[1].second)
    }

    @Test
    fun `coverage weights normalize to one`() {
        val frequencies = FrequencyMiner.mine(BuiltinCorpus.corpus())
        val weights = frequencies.coverageWeights(
            listOf(
                "xml-tag:LinearLayout",
                "xml-tag:TextView",
                "xml-tag:NoSuchWidget",
                "compose-function:androidx.compose.material3.TextKt/Text",
            ),
        )
        assertFalse("xml-tag:NoSuchWidget" in weights)
        assertEquals(1.0, weights.values.sum(), 1e-9)
    }

    @Test
    fun `fuzzer is deterministic per seed`() {
        val corpus = BuiltinCorpus.corpus()
        val case = corpus["xml-login-form"]!!
        val first = CorpusFuzzer(seed = 42).mutations(case, 20)
        val second = CorpusFuzzer(seed = 42).mutations(case, 20)
        assertEquals(first, second)
        val otherSeed = CorpusFuzzer(seed = 43).mutations(case, 20)
        assertTrue(first != otherSeed)
    }

    @Test
    fun `fuzzer actually mutates`() {
        val corpus = BuiltinCorpus.corpus()
        val case = corpus["compose-login"]!!
        val mutations = CorpusFuzzer(seed = 7).mutations(case, 30)
        assertTrue(mutations.any { it.source != case.source })
        assertTrue(mutations.all { it.description.isNotBlank() })
    }

    @Test
    fun `seeded random sequence is stable`() {
        val random = SeededRandom(1234)
        val sequence = (0 until 5).map { random.nextInt(1000) }
        val replay = SeededRandom(1234)
        assertEquals(sequence, (0 until 5).map { replay.nextInt(1000) })
        assertTrue(sequence.all { it in 0 until 1000 })
    }

    @Test
    fun `minimizer shrinks a failing case`() {
        val source = (1..20).joinToString("\n") { line ->
            if (line == 10) "KEEP_THIS_LINE" else "filler line $line"
        }
        val result = Minimizer.minimize(source) { candidate ->
            "KEEP_THIS_LINE" in candidate
        }
        assertEquals("KEEP_THIS_LINE", result.minimized)
        assertTrue(result.evaluations <= Minimizer.DEFAULT_BUDGET)
    }

    @Test
    fun `minimizer returns original when predicate never holds`() {
        val result = Minimizer.minimize("a\nb\nc") { false }
        assertEquals("a\nb\nc", result.minimized)
    }

    @Test
    fun `corpus differential run mints evidence into registry`() {
        val corpus = BuiltinCorpus.corpus()
        val entries = corpus.entryIds().map { entryId ->
            val kindLabel = entryId.substringBefore(':')
            val rest = entryId.substringAfter(':')
            SurfaceEntry(
                kind = SurfaceKind.entries.first { it.label == kindLabel },
                owner = rest.substringBeforeLast('/', ""),
                name = rest.substringAfterLast('/'),
                library = LibraryRef("builtin-corpus", BuiltinCorpus.VERSION),
            )
        }
        val registry = CoverageRegistry(SurfaceDenominator(entries))
        val result = CorpusRunner().runDifferential(
            corpus = corpus,
            oracleFor = { case -> SubjectRenderers.forKind(case.kind) },
            registry = registry,
            runId = "test-run",
        )
        assertEquals(corpus.size, result.results.size)
        assertTrue(result.violations.isEmpty(), result.violations.toString())
        val snapshot = registry.snapshot()
        val l1 = snapshot.ratioAt(FidelityLevel.L1_LAYOUT)
        assertTrue(l1.covered == 0, "self-reference must not prove L1, got $l1")
        // Self-reference evidence must be labeled as such, never as Android.
        assertTrue(
            registry.allEvidence.all { it.oracleId.startsWith("self-reference") },
        )
    }

    @Test
    fun `fuzz run over builtin corpus finds no crashes`() {
        val result = CorpusRunner().runFuzz(
            corpus = BuiltinCorpus.corpus(),
            seed = 20261231,
            mutationsPerCase = 10,
        )
        assertEquals(BuiltinCorpus.corpus().size * 10, result.executed)
        assertTrue(
            result.passed,
            result.failures.joinToString("\n") {
                "${it.caseId}#${it.mutationIndex} ${it.description}: ${it.reason}"
            },
        )
    }
}
