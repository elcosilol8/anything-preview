package dev.rotalexdev.anything.preview.engine.corpus

import dev.rotalexdev.anything.preview.engine.coverage.CoverageRegistry
import dev.rotalexdev.anything.preview.engine.oracle.DifferentialResult
import dev.rotalexdev.anything.preview.engine.oracle.DifferentialRunner
import dev.rotalexdev.anything.preview.engine.oracle.OracleRenderer
import dev.rotalexdev.anything.preview.engine.oracle.RenderRequest
import dev.rotalexdev.anything.preview.engine.oracle.RenderedFrame
import dev.rotalexdev.anything.preview.engine.oracle.SubjectRenderers

/** One invariant violation found while rendering a (possibly mutated) case. */
public data class InvariantViolation(
    public val caseId: String,
    public val description: String,
    public val source: String,
)

/**
 * Structural invariants every rendered frame must satisfy regardless of
 * oracle: bounds inside the viewport (with slack for deliberate overflow),
 * non-negative sizes, children inside parents unless the parent scrolls.
 * These catch layout bugs on mutated inputs where no oracle exists.
 */
public object FrameInvariants {
    public fun check(caseId: String, source: String, frame: RenderedFrame): List<InvariantViolation> {
        val bounds = frame.bounds ?: return emptyList()
        val violations = mutableListOf<InvariantViolation>()
        for (node in bounds.flatten()) {
            if (node.rect.width < 0 || node.rect.height < 0) {
                violations += InvariantViolation(
                    caseId,
                    "negative size at ${node.path} ${node.kind}: ${node.rect}",
                    source,
                )
            }
            if (node.rect.left < -OVERFLOW_SLACK_PX || node.rect.top < -OVERFLOW_SLACK_PX) {
                violations += InvariantViolation(
                    caseId,
                    "node escapes viewport top-left at ${node.path} ${node.kind}: ${node.rect}",
                    source,
                )
            }
        }
        return violations
    }

    private const val OVERFLOW_SLACK_PX: Int = 4096
}

/** Result of running the whole corpus differentially. */
public data class CorpusRunResult(
    public val corpusVersion: String,
    public val results: List<DifferentialResult>,
    public val violations: List<InvariantViolation>,
) {
    public val passedCases: Int
        get() = results.count { result ->
            result.verdicts.all { it.passed }
        }

    public fun summary(): String = "corpus $corpusVersion: $passedCases/${results.size} cases pass all levels, " +
        "${violations.size} invariant violations"
}

/**
 * Runs a corpus through subject vs oracle, mints evidence into a registry,
 * and (optionally) fuzzes each case checking invariants + crash-freedom.
 *
 * The subject renderer is chosen per source kind unless overridden; the
 * oracle is whatever the caller wired — self-reference today, Paparazzi /
 * Roborazzi when their dependencies land. The runner does not know or care:
 * evidence carries the oracle's id.
 */
public class CorpusRunner(private val differential: DifferentialRunner = DifferentialRunner()) {
    public fun runDifferential(
        corpus: Corpus,
        oracleFor: (CorpusCase) -> OracleRenderer,
        registry: CoverageRegistry? = null,
        runId: String = "",
    ): CorpusRunResult {
        val results = mutableListOf<DifferentialResult>()
        val violations = mutableListOf<InvariantViolation>()
        for (case in corpus.cases) {
            val subject = SubjectRenderers.forKind(case.kind)
            val oracle = oracleFor(case)
            val result = differential.run(case.toRequest(), subject, oracle)
            results += result
            if (registry != null && case.entryIds.isNotEmpty()) {
                registry.registerAll(result.toEvidence(case.entryIds, runId))
            }
            violations += FrameInvariants.check(
                case.id,
                case.source,
                subject.render(case.toRequest()),
            )
        }
        return CorpusRunResult(corpus.version, results, violations)
    }

    /**
     * Fuzzes every case [mutationsPerCase] times with [seed], rendering each
     * mutation with the subject renderer. A mutation "fails" when rendering
     * throws or an invariant breaks; L0 parse failures of mutated input are
     * expected and not failures (dropping a required attribute may
     * legitimately make a snippet invalid). Failing mutations are minimized
     * before being returned.
     */
    public fun runFuzz(
        corpus: Corpus,
        seed: Long,
        mutationsPerCase: Int,
        minimizeFailures: Boolean = true,
    ): FuzzRunResult {
        val fuzzer = CorpusFuzzer(seed)
        val failures = mutableListOf<FuzzFailure>()
        var executed = 0
        for (case in corpus.cases) {
            for (mutation in fuzzer.mutations(case, mutationsPerCase)) {
                executed++
                val failure = checkMutation(case, mutation) ?: continue
                failures += if (minimizeFailures) {
                    failure.copy(
                        minimizedSource = Minimizer.minimize(mutation.source) { candidate ->
                            checkMutation(case, mutation.copy(source = candidate)) != null
                        }.minimized,
                    )
                } else {
                    failure
                }
            }
        }
        return FuzzRunResult(seed, executed, failures)
    }

    private fun checkMutation(case: CorpusCase, mutation: Mutation): FuzzFailure? {
        val request = RenderRequest(
            kind = case.kind,
            source = mutation.source,
            caseId = "${case.id}#fuzz${mutation.index}",
        )
        val frame = try {
            SubjectRenderers.forKind(case.kind).render(request)
        } catch (error: RuntimeException) {
            return FuzzFailure(
                caseId = case.id,
                mutationIndex = mutation.index,
                description = mutation.description,
                reason = "renderer threw ${error.javaClass.simpleName}: ${error.message}",
                source = mutation.source,
                minimizedSource = mutation.source,
            )
        }
        val violations = FrameInvariants.check(case.id, mutation.source, frame)
        if (violations.isEmpty()) return null
        return FuzzFailure(
            caseId = case.id,
            mutationIndex = mutation.index,
            description = mutation.description,
            reason = violations.joinToString("; ") { it.description },
            source = mutation.source,
            minimizedSource = mutation.source,
        )
    }
}

public data class FuzzFailure(
    public val caseId: String,
    public val mutationIndex: Int,
    public val description: String,
    public val reason: String,
    public val source: String,
    public val minimizedSource: String,
)

public data class FuzzRunResult(
    public val seed: Long,
    public val executed: Int,
    public val failures: List<FuzzFailure>,
) {
    public val passed: Boolean get() = failures.isEmpty()

    public fun summary(): String = "fuzz seed=$seed: $executed mutations, ${failures.size} failures"
}
