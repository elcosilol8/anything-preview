package dev.rotalexdev.anything.preview.unified.runtime

/** A position in expression source, 1-based. Carried by AST nodes and errors. */
public data class SourcePos(public val line: Int, public val column: Int) {
    override fun toString(): String = "$line:$column"
}

/**
 * Base type for every failure the runtime reports to its caller. Evaluation
 * never leaks raw Kotlin exceptions for user-level mistakes (wrong types,
 * unknown names, arity, budget): they all surface as [EvalException] with a
 * message written for the preview author and, when known, a [pos].
 */
public open class EvalException(message: String, public val pos: SourcePos? = null) :
    RuntimeException(if (pos != null) "$message (at $pos)" else message)

/** A value of the wrong type reached an operator, index, call or host function. */
public class TypeMismatchException(message: String, pos: SourcePos? = null) : EvalException(message, pos)

/** A variable or member that does not exist in scope. */
public class UndefinedNameException(public val name: String, pos: SourcePos? = null) :
    EvalException("Undefined name '$name'", pos)

/** A call with the wrong number of arguments, or a call of a non-function. */
public class ArityException(message: String, pos: SourcePos? = null) : EvalException(message, pos)

/** The deterministic step budget ran out; evaluation stops immediately. */
public class BudgetExceededException(public val limit: Long, public val used: Long) :
    EvalException("Step budget exceeded: used $used of $limit steps")

/** Source text that does not parse as an expression. */
public class ParseException(message: String, pos: SourcePos) : EvalException(message, pos)

/**
 * Deterministic step budget: the only resource limit evaluation obeys.
 *
 * No wall-clock, no randomness — the same expression with the same inputs
 * always consumes the same number of steps and either completes or fails at
 * exactly the same point, on every machine. That is what makes preview
 * results reproducible and testable. The evaluator charges 1 step per AST
 * node evaluated and 1 per function call; host functions charge for the
 * work they do through [CallContext.consume] (the standard library charges
 * per element it iterates or produces, so `range(0, 1000000000)` fails by
 * budget instead of by memory).
 */
public class Budget(public val maxSteps: Long) {
    init {
        require(maxSteps > 0) { "maxSteps must be > 0" }
    }

    public var usedSteps: Long = 0
        private set

    public val remainingSteps: Long get() = maxSteps - usedSteps

    public val isExhausted: Boolean get() = usedSteps >= maxSteps

    /** Charges [steps]; throws [BudgetExceededException] when the limit is crossed. */
    public fun consume(steps: Long = 1) {
        require(steps >= 0) { "steps must be >= 0" }
        usedSteps += steps
        if (usedSteps > maxSteps) throw BudgetExceededException(maxSteps, usedSteps)
    }

    public companion object {
        /** Generous default for interactive previews: 100k AST/host steps. */
        public const val DEFAULT_MAX_STEPS: Long = 100_000

        public fun default(): Budget = Budget(DEFAULT_MAX_STEPS)
    }
}

/**
 * What a host function sees while it runs: the shared [budget] and the
 * ability to call back into a [Value.Func] argument (map/filter/fold and
 * frontend callbacks) with arity and budget checks applied uniformly.
 */
public class CallContext internal constructor(
    public val budget: Budget,
    private val caller: (Value.Func, List<Value>, SourcePos?) -> Value,
) {
    /** Charges the shared budget for host-side work. */
    public fun consume(steps: Long = 1) {
        budget.consume(steps)
    }

    /** Calls [func] with arity checking and the standard per-call charge. */
    public fun call(func: Value.Func, args: List<Value>): Value = caller(func, args, null)
}
