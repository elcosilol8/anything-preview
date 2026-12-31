package dev.rotalexdev.anything.preview.engine.corpus

/**
 * Failure minimization by delta debugging (ddmin over lines, then over
 * attribute/argument fragments).
 *
 * A fuzz failure in a 40-line layout is not actionable; the minimized case
 * usually is. [minimize] takes a predicate "this source still fails" and
 * returns a smaller source that still satisfies it, with a bounded number
 * of predicate evaluations so CI time stays predictable. The predicate is
 * the caller's: crash, L0 failure, bounds invariant violation, oracle
 * mismatch — minimization does not care which.
 */
public data class MinimizationResult(
    public val original: String,
    public val minimized: String,
    public val evaluations: Int,
    public val budgetExhausted: Boolean,
) {
    public val originalLines: Int get() = original.count { it == '\n' } + 1
    public val minimizedLines: Int get() = minimized.count { it == '\n' } + 1
}

public object Minimizer {
    public const val DEFAULT_BUDGET: Int = 400

    public fun minimize(
        source: String,
        budget: Int = DEFAULT_BUDGET,
        stillFails: (String) -> Boolean,
    ): MinimizationResult {
        require(budget > 0) { "minimization budget must be positive" }
        var evaluations = 0
        fun test(candidate: String): Boolean {
            if (evaluations >= budget) return false
            evaluations++
            return candidate.isNotBlank() && stillFails(candidate)
        }
        if (!test(source)) {
            return MinimizationResult(source, source, evaluations, budgetExhausted = false)
        }
        var current = ddminLines(source) { test(it) }
        current = ddminFragments(current) { test(it) }
        return MinimizationResult(
            original = source,
            minimized = current,
            evaluations = evaluations,
            budgetExhausted = evaluations >= budget,
        )
    }

    /**
     * Classic ddmin: try removing chunks of lines at decreasing granularity.
     * Guarantees a 1-minimal result (no single line removable) when the
     * budget allows the final pass.
     */
    private fun ddminLines(source: String, test: (String) -> Boolean): String {
        var lines = source.lines().toMutableList()
        var granularity = 2
        while (lines.size >= 2) {
            val chunkSize = maxOf(1, lines.size / granularity)
            var reduced = false
            var start = 0
            while (start < lines.size) {
                val candidate = lines.filterIndexed { index, _ ->
                    index < start || index >= start + chunkSize
                }
                if (candidate.isNotEmpty() && test(candidate.joinToString("\n"))) {
                    lines = candidate.toMutableList()
                    reduced = true
                    granularity = maxOf(2, granularity - 1)
                } else {
                    start += chunkSize
                }
            }
            if (!reduced) {
                if (granularity >= lines.size) break
                granularity = minOf(lines.size, granularity * 2)
            }
        }
        return lines.joinToString("\n")
    }

    /**
     * Second pass over space-separated fragments within each line: removes
     * attributes / arguments that are not needed to reproduce the failure.
     */
    private fun ddminFragments(source: String, test: (String) -> Boolean): String {
        var current = source
        var changed = true
        while (changed) {
            changed = false
            val fragments = fragmentRanges(current)
            for (range in fragments) {
                val candidate = current.removeRange(range).replace(Regex("[ ]{2,}"), " ")
                if (candidate != current && test(candidate)) {
                    current = candidate
                    changed = true
                    break
                }
            }
        }
        return current
    }

    /** Ranges of `name="value"` attributes and `name = value,` arguments. */
    private fun fragmentRanges(source: String): List<IntRange> {
        val ranges = mutableListOf<IntRange>()
        for (match in ATTRIBUTE_FRAGMENT.findAll(source)) {
            ranges += expandLeadingSpace(source, match.range)
        }
        for (match in ARGUMENT_FRAGMENT.findAll(source)) {
            ranges += expandLeadingSpace(source, match.range)
        }
        return ranges.sortedByDescending { it.last }
    }

    private fun expandLeadingSpace(source: String, range: IntRange): IntRange {
        var start = range.first
        while (start > 0 && source[start - 1] == ' ') start--
        return start..range.last
    }

    private val ATTRIBUTE_FRAGMENT: Regex =
        Regex("""[A-Za-z_][A-Za-z0-9_:.\-]*="[^"]*"""")
    private val ARGUMENT_FRAGMENT: Regex =
        Regex("""[A-Za-z_][A-Za-z0-9_]*\s*=\s*[^,(){}]+,?""")
}
