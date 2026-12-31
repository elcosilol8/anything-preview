package dev.rotalexdev.anything.preview.compose

/**
 * Configuration, hooks, results and the stateful preview session.
 *
 * Determinism contract: given the same source, config and inputs, a
 * session always produces the same tree, the same step count and the
 * same action ids. There is no clock, no randomness and no hash-order
 * iteration anywhere in evaluation; budgets are counted in interpreter
 * steps, not wall time, so a runaway preview fails identically on
 * every machine.
 */

public enum class UnknownPolicy {
    /** Keep the node/modifier verbatim as [UiNode.Generic] / [ModifierSpec.Generic]. */
    Lenient,

    /** Fail evaluation — useful to catch typos in strict tooling. */
    Error,
}

public data class PreviewConfig(
    /** Interpreter steps (statements + expressions + calls) per evaluation. */
    public val maxSteps: Long = 100_000,
    /** Maximum emitted nodes per evaluation. */
    public val maxNodes: Int = 10_000,
    /** Maximum component nesting depth. */
    public val maxComponentDepth: Int = 100,
    /** Maximum user-function / lambda call depth. */
    public val maxCallDepth: Int = 200,
    /** Maximum parser nesting depth. */
    public val maxParseDepth: Int = 200,
    public val unknownComponent: UnknownPolicy = UnknownPolicy.Lenient,
    public val unknownModifier: UnknownPolicy = UnknownPolicy.Lenient,
    /**
     * Values for entry-function parameters, by name. Kotlin primitives,
     * strings, lists and `null` are converted; anything else is stringified.
     */
    public val inputs: Map<String, Any?> = emptyMap(),
) {
    init {
        require(maxSteps > 0) { "maxSteps must be positive" }
        require(maxNodes > 0) { "maxNodes must be positive" }
        require(maxComponentDepth > 0) { "maxComponentDepth must be positive" }
        require(maxCallDepth > 0) { "maxCallDepth must be positive" }
    }
}

/**
 * Observation / interception points. All methods have no-op defaults;
 * implement the interface or use the [hooks] builder. Throwing
 * [PreviewAbortException] from any hook cancels evaluation cleanly.
 */
public interface PreviewHooks {
    /** Called (throttled, every 64 steps) with the running step count. */
    public fun onStep(stepsUsed: Long) {}

    /** Called before a component call is evaluated, with its source name. */
    public fun onComponentCall(name: String, span: SourceSpan) {}

    /**
     * Called after a node is built, before it is emitted. Return the node
     * to emit — return a modified copy to transform the tree, or the node
     * itself (the default) to keep it.
     */
    public fun onNodeEmitted(node: UiNode): UiNode = node

    /** Non-fatal notes (lenient fallbacks, ignored arguments, …). */
    public fun onDiagnostic(message: String, span: SourceSpan) {}

    /** Called once when evaluation fails, with the structured error. */
    public fun onError(error: PreviewError) {}

    public companion object {
        public val NONE: PreviewHooks = object : PreviewHooks {}
    }
}

/** Builder behind [hooks]; every slot is optional. */
@PreviewDsl
public class HookBuilder {
    public var onStep: ((Long) -> Unit)? = null
    public var onComponentCall: ((String, SourceSpan) -> Unit)? = null
    public var onNodeEmitted: ((UiNode) -> UiNode)? = null
    public var onDiagnostic: ((String, SourceSpan) -> Unit)? = null
    public var onError: ((PreviewError) -> Unit)? = null

    internal fun build(): PreviewHooks {
        val step = onStep
        val call = onComponentCall
        val nodeFn = onNodeEmitted
        val diagnostic = onDiagnostic
        val errorFn = onError
        return object : PreviewHooks {
            override fun onStep(stepsUsed: Long) {
                step?.invoke(stepsUsed)
            }
            override fun onComponentCall(name: String, span: SourceSpan) {
                call?.invoke(name, span)
            }
            override fun onNodeEmitted(node: UiNode): UiNode = nodeFn?.invoke(node) ?: node
            override fun onDiagnostic(message: String, span: SourceSpan) {
                diagnostic?.invoke(message, span)
            }
            override fun onError(error: PreviewError) {
                errorFn?.invoke(error)
            }
        }
    }
}

public fun hooks(block: HookBuilder.() -> Unit): PreviewHooks = HookBuilder().apply(block).build()

/** Outcome of one evaluation. Never throws for source-level problems. */
public sealed interface PreviewResult {
    public val stepsUsed: Long
    public val diagnostics: List<String>
    public val isSuccess: Boolean get() = this is Success
    public val rootOrNull: UiNode? get() = (this as? Success)?.root
    public val errorOrNull: PreviewError? get() = (this as? Failure)?.error

    public data class Success(
        /** Single root, or a [UiNode.Fragment] wrapping several roots. */
        public val root: UiNode,
        /** Top-level nodes as emitted, before fragment wrapping. */
        public val roots: List<UiNode>,
        override val stepsUsed: Long,
        override val diagnostics: List<String> = emptyList(),
        /** Click action ids a session can dispatch, in tree order. */
        public val actionIds: List<String> = root.actionIds(),
    ) : PreviewResult

    public data class Failure(
        public val error: PreviewError,
        override val stepsUsed: Long = 0,
        override val diagnostics: List<String> = emptyList(),
    ) : PreviewResult

    /** The root, or throws the failure as a [PreviewException]. */
    public fun rootOrThrow(): UiNode = when (this) {
        is Success -> root
        is Failure -> throw EvalException(error.message, error.span)
    }

    /** Deterministic text dump of the tree, or of the error. */
    public fun dump(): String = when (this) {
        is Success -> root.dump()
        is Failure -> "ERROR $error"
    }
}

/**
 * A stateful preview session: `remember` slots and click handlers live
 * here, so [dispatchClick] can mutate state and re-evaluate the last
 * source (a miniature recomposition). One session = one preview surface;
 * create a new one for a fresh composition. Not thread-safe by design —
 * previews are evaluated on one thread, deterministically.
 */
public class ComposePreviewSession(
    public val config: PreviewConfig = PreviewConfig(),
    public val hooks: PreviewHooks = PreviewHooks.NONE,
) {
    internal val rememberSlots: MutableMap<Int, Value> = LinkedHashMap()
    internal var handlers: Map<String, CapturedHandler> = emptyMap()
    private var lastSource: String? = null
    private var lastSpec: PreviewSpec? = null

    /** Steps consumed by the most recent evaluation/dispatch. */
    public var lastStepsUsed: Long = 0
        private set

    public var lastResult: PreviewResult? = null
        private set

    /** Parses and evaluates Compose [source] (snippet or full file). */
    public fun evaluate(source: String): PreviewResult {
        lastSource = source
        lastSpec = null
        val result = runEvaluation { evaluator -> evaluator.evaluateSource(source) }
        lastResult = result
        return result
    }

    /** Evaluates a [PreviewSpec] built with the [preview] DSL. */
    public fun evaluate(spec: PreviewSpec): PreviewResult {
        lastSpec = spec
        lastSource = spec.source
        val result = if (spec.source != null) {
            runEvaluation { evaluator -> evaluator.evaluateSource(spec.source) }
        } else {
            val (root, dslHandlers) = spec.buildDsl()
                ?: (UiNode.Fragment() to emptyMap())
            handlers = LinkedHashMap(dslHandlers)
            PreviewResult.Success(root, listOf(root), stepsUsed = 0)
        }
        lastResult = result
        return result
    }

    /**
     * Runs the click handler registered under [actionId] (or the handler
     * of the node with id [actionId], e.g. `"0/2"`), then re-evaluates
     * the last source with `remember` state preserved and returns the
     * new tree. Unknown ids are a [PreviewResult.Failure], not a throw.
     */
    public fun dispatchClick(actionId: String): PreviewResult {
        val handler = handlers[actionId] ?: handlers["click@$actionId"]
        if (handler == null) {
            val failure = PreviewResult.Failure(
                PreviewError(PreviewErrorKind.Eval, "no click handler registered for '$actionId'"),
                stepsUsed = 0,
            )
            lastResult = failure
            return failure
        }
        val clickResult = runEvaluation { evaluator -> evaluator.invokeHandler(handler) }
        if (clickResult is PreviewResult.Failure) {
            lastResult = clickResult
            return clickResult
        }
        val source = lastSource
        val spec = lastSpec
        val result = when {
            source != null -> runEvaluation { evaluator -> evaluator.evaluateSource(source) }
            spec != null -> evaluate(spec)
            else -> clickResult
        }
        lastResult = result
        return result
    }

    /** Click action ids from the most recent successful evaluation. */
    public fun actionIds(): List<String> = handlers.keys.toList()

    /** Drops `remember` state, handlers and the last source/result. */
    public fun reset() {
        rememberSlots.clear()
        handlers = emptyMap()
        lastSource = null
        lastSpec = null
        lastResult = null
        lastStepsUsed = 0
    }

    private fun runEvaluation(block: (Evaluator) -> PreviewResult): PreviewResult {
        val evaluator = Evaluator(this, config, hooks)
        val result = try {
            block(evaluator)
        } catch (e: PreviewException) {
            val error = e.toError()
            hooks.onError(error)
            PreviewResult.Failure(error, evaluator.stepsUsed, evaluator.diagnostics.toList())
        } catch (e: StackOverflowError) {
            val error = PreviewError(
                PreviewErrorKind.DepthExceeded,
                "evaluation nested too deeply (stack overflow guard)",
            )
            hooks.onError(error)
            PreviewResult.Failure(error, evaluator.stepsUsed, evaluator.diagnostics.toList())
        }
        lastStepsUsed = result.stepsUsed
        return result
    }
}

/**
 * One-shot entry point: evaluate Compose [source] in a throwaway session.
 *
 * ```
 * val result = composeSource("""
 *     Column(Modifier.padding(16.dp)) {
 *         Text("Hola")
 *         Button(onClick = {}) { Text("OK") }
 *     }
 * """)
 * println(result.dump())
 * ```
 */
public fun composeSource(
    source: String,
    config: PreviewConfig = PreviewConfig(),
    hooks: PreviewHooks = PreviewHooks.NONE,
): PreviewResult = ComposePreviewSession(config, hooks).evaluate(source)
