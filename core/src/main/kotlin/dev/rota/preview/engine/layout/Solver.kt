package dev.rota.preview.engine.layout

import kotlin.math.abs

/**
 * Weighted linear constraint solver in the Cassowary family (proposal 4).
 *
 * Cassowary solves `minimize Σ strengthᵢ · violationᵢ²` subject to required
 * constraints. This implementation solves exactly that quadratic program:
 * required equalities and active required inequalities enter a KKT system,
 * soft constraints form the quadratic objective, and inequalities (soft or
 * required) are handled by an active-set loop that activates the most
 * violated constraint and re-solves. Strengths are weights, so a STRONG
 * constraint beats any number of WEAK ones only in aggregate — the same
 * semantics ConstraintLayout's solver exposes, with stay constraints
 * keeping under-determined variables at their suggested values.
 *
 * Honest limits: no incremental re-solve (each solve is from scratch;
 * layouts are small), no edit variables, and contradictory required
 * constraints are reported in [SolveResult.unsatisfiedRequired] with the
 * least-squares compromise instead of throwing.
 */
public enum class Strength(public val weight: Double) {
    REQUIRED(Double.POSITIVE_INFINITY),
    STRONG(1_000_000.0),
    MEDIUM(1_000.0),
    WEAK(1.0),
    STAY(0.001),
}

public enum class Relation { EQ, GE, LE }

/** Linear expression `Σ coefᵢ·varᵢ + constant` over solver variables. */
public class LinExpr(
    public val terms: Map<Int, Double>,
    public val constant: Double = 0.0,
) {
    public operator fun plus(other: LinExpr): LinExpr {
        val merged = terms.toMutableMap()
        for ((variable, coef) in other.terms) {
            merged[variable] = (merged[variable] ?: 0.0) + coef
        }
        return LinExpr(merged.filterValues { abs(it) > EPS }, constant + other.constant)
    }

    public operator fun minus(other: LinExpr): LinExpr = plus(other.times(-1.0))

    public operator fun times(scale: Double): LinExpr =
        LinExpr(terms.mapValues { it.value * scale }, constant * scale)

    public operator fun plus(value: Double): LinExpr = LinExpr(terms, constant + value)

    public operator fun minus(value: Double): LinExpr = LinExpr(terms, constant - value)

    public fun evaluate(values: DoubleArray): Double {
        var result = constant
        for ((variable, coef) in terms) result += coef * values[variable]
        return result
    }

    public companion object {
        private const val EPS = 1e-12

        public fun variable(index: Int): LinExpr = LinExpr(mapOf(index to 1.0))
        public fun constant(value: Double): LinExpr = LinExpr(emptyMap(), value)
    }
}

public data class LinConstraint(
    public val expr: LinExpr,
    public val relation: Relation,
    public val strength: Strength,
    public val label: String = "",
) {
    /** Signed violation: 0 when satisfied, positive magnitude when not. */
    public fun violation(values: DoubleArray): Double {
        val value = expr.evaluate(values)
        return when (relation) {
            Relation.EQ -> abs(value)
            Relation.GE -> maxOf(0.0, -value)
            Relation.LE -> maxOf(0.0, value)
        }
    }
}

public data class SolveResult(
    public val values: DoubleArray,
    public val unsatisfiedRequired: List<LinConstraint>,
    public val objective: Double,
    public val iterations: Int,
) {
    public fun value(variable: Int): Double = values[variable]

    override fun equals(other: Any?): Boolean =
        other is SolveResult && values.contentEquals(other.values) &&
            unsatisfiedRequired == other.unsatisfiedRequired

    override fun hashCode(): Int = values.contentHashCode()
}

public class WeightedSolver(public val variableCount: Int) {
    private val constraints = mutableListOf<LinConstraint>()
    private val suggested = DoubleArray(variableCount)

    public fun suggest(variable: Int, value: Double) {
        suggested[variable] = value
    }

    public fun add(
        expr: LinExpr,
        relation: Relation,
        strength: Strength,
        label: String = "",
    ): WeightedSolver {
        constraints += LinConstraint(expr, relation, strength, label)
        return this
    }

    public fun addEq(expr: LinExpr, strength: Strength, label: String = ""): WeightedSolver =
        add(expr, Relation.EQ, strength, label)

    public fun addGe(expr: LinExpr, strength: Strength, label: String = ""): WeightedSolver =
        add(expr, Relation.GE, strength, label)

    public fun addLe(expr: LinExpr, strength: Strength, label: String = ""): WeightedSolver =
        add(expr, Relation.LE, strength, label)

    public val constraintCount: Int get() = constraints.size

    public fun solve(): SolveResult {
        val requiredEq = constraints.filter {
            it.strength == Strength.REQUIRED && it.relation == Relation.EQ
        }
        val requiredIneq = constraints.filter {
            it.strength == Strength.REQUIRED && it.relation != Relation.EQ
        }
        val soft = constraints.filter { it.strength != Strength.REQUIRED }
        val activeRequired = mutableListOf<LinConstraint>()
        val activeSoftIneq = mutableSetOf<LinConstraint>()
        var values = suggested.copyOf()
        var iterations = 0
        while (iterations < MAX_ITERATIONS) {
            iterations++
            values = solveQuadratic(requiredEq + activeRequired, soft, activeSoftIneq)
            val violatedRequired = requiredIneq
                .filter { it !in activeRequired && it.violation(values) > TOLERANCE }
                .maxByOrNull { it.violation(values) }
            val violatedSoft = soft
                .filter {
                    it.relation != Relation.EQ && it !in activeSoftIneq &&
                        it.violation(values) > TOLERANCE
                }
                .maxByOrNull { it.violation(values) * it.strength.weight }
            // Release soft inequalities that became slack again.
            val slackSoft = activeSoftIneq.filter { slack(it, values) > TOLERANCE }
            if (violatedRequired == null && violatedSoft == null && slackSoft.isEmpty()) break
            if (violatedRequired != null) {
                activeRequired += violatedRequired.asEquality()
            } else if (violatedSoft != null) {
                activeSoftIneq += violatedSoft
            } else {
                activeSoftIneq.removeAll(slackSoft.toSet())
            }
        }
        val unsatisfied = constraints
            .filter { it.strength == Strength.REQUIRED && it.violation(values) > 1e-6 }
        return SolveResult(values, unsatisfied, objective(values, soft), iterations)
    }

    private fun slack(constraint: LinConstraint, values: DoubleArray): Double {
        val value = constraint.expr.evaluate(values)
        return when (constraint.relation) {
            Relation.GE -> value
            Relation.LE -> -value
            Relation.EQ -> 0.0
        }
    }

    private fun LinConstraint.asEquality(): LinConstraint =
        LinConstraint(expr, Relation.EQ, Strength.REQUIRED, label)

    private fun objective(values: DoubleArray, soft: List<LinConstraint>): Double =
        soft.sumOf { constraint ->
            val violation = constraint.violation(values)
            constraint.strength.weight * violation * violation
        }

    /**
     * Minimizes the soft quadratic subject to hard equalities, via the KKT
     * system `[Q Aᵀ; A 0] [x; λ] = [-c; b]`, solved by Gaussian elimination
     * with partial pivoting. A tiny stay regularization keeps Q positive
     * definite for free variables.
     */
    private fun solveQuadratic(
        hardEq: List<LinConstraint>,
        soft: List<LinConstraint>,
        activeSoftIneq: Set<LinConstraint>,
    ): DoubleArray {
        val n = variableCount
        val q = Array(n) { DoubleArray(n) }
        val c = DoubleArray(n)
        for (i in 0 until n) {
            q[i][i] += Strength.STAY.weight
            c[i] += -Strength.STAY.weight * suggested[i]
        }
        for (constraint in soft) {
            val isActiveIneq = constraint.relation != Relation.EQ && constraint in activeSoftIneq
            if (constraint.relation != Relation.EQ && !isActiveIneq) continue
            accumulate(q, c, constraint)
        }
        val m = hardEq.size
        val size = n + m
        val matrix = Array(size) { DoubleArray(size + 1) }
        for (i in 0 until n) {
            for (j in 0 until n) matrix[i][j] = q[i][j]
            matrix[i][size] = -c[i]
        }
        for ((row, constraint) in hardEq.withIndex()) {
            for ((variable, coef) in constraint.expr.terms) {
                matrix[n + row][variable] = coef
                matrix[variable][n + row] = coef
            }
            matrix[n + row][size] = -constraint.expr.constant
        }
        val solution = gaussianSolve(matrix, size)
        return DoubleArray(n) { solution[it] }
    }

    private fun accumulate(q: Array<DoubleArray>, c: DoubleArray, constraint: LinConstraint) {
        val weight = constraint.strength.weight
        val terms = constraint.expr.terms.entries.toList()
        for ((varI, coefI) in terms) {
            c[varI] += weight * coefI * constraint.expr.constant
            for ((varJ, coefJ) in terms) {
                q[varI][varJ] += weight * coefI * coefJ
            }
        }
    }

    private fun gaussianSolve(matrix: Array<DoubleArray>, size: Int): DoubleArray {
        val a = Array(size) { row -> matrix[row].copyOf() }
        val pivotRowOfColumn = IntArray(size) { -1 }
        var row = 0
        for (column in 0 until size) {
            var pivot = -1
            var best = PIVOT_EPS
            for (candidate in row until size) {
                if (abs(a[candidate][column]) > best) {
                    best = abs(a[candidate][column])
                    pivot = candidate
                }
            }
            if (pivot == -1) continue
            a[row] = a[pivot].also { a[pivot] = a[row] }
            pivotRowOfColumn[column] = row
            val divisor = a[row][column]
            for (j in column..size) a[row][j] /= divisor
            for (other in 0 until size) {
                if (other == row) continue
                val factor = a[other][column]
                if (abs(factor) < PIVOT_EPS) continue
                for (j in column..size) a[other][j] -= factor * a[row][j]
            }
            row++
            if (row >= size) break
        }
        val solution = DoubleArray(size)
        for (column in 0 until size) {
            val pivotRow = pivotRowOfColumn[column]
            solution[column] = if (pivotRow >= 0) a[pivotRow][size] else 0.0
        }
        return solution
    }

    public companion object {
        private const val MAX_ITERATIONS = 256
        private const val TOLERANCE = 1e-7
        private const val PIVOT_EPS = 1e-10
    }
}
