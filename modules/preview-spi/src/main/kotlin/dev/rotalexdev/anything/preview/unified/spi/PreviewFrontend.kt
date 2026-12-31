package dev.rotalexdev.anything.preview.unified.spi

import dev.rotalexdev.anything.preview.unified.ir.PreviewResult

/**
 * Evidence level a frontend claims for its coverage, weakest to strongest.
 * The exact criteria per level and the oracle rule ("no evidence, it does
 * not count") are defined by the coverage module; the enum lives in the SPI
 * so a frontend can declare its level without a dependency cycle
 * (`coverage` depends on `spi`, never the reverse).
 *
 * [UNPROVEN] is not a level of proof: it is the absence of counted
 * evidence, kept distinct from [L0] (parse/evaluate proven by evidence)
 * so a frontend with no evidence cannot be read as proven at L0. Its
 * [rank] is -1; L0..L5 keep ranks 0..5. Note [UNPROVEN] is declared first,
 * so ordinals of L0..L5 shifted by one when it was added: persist [rank]
 * or the entry name, never the ordinal.
 */
public enum class CoverageLevel(public val rank: Int) {
    UNPROVEN(-1),
    L0(0),
    L1(1),
    L2(2),
    L3(3),
    L4(4),
    L5(5),
    ;

    /** True for L0..L5; false only for [UNPROVEN]. */
    public val isProven: Boolean get() = this != UNPROVEN

    public companion object {
        /** Level with [rank] (-1..5), or null outside that range. */
        public fun fromRank(rank: Int): CoverageLevel? = entries.firstOrNull { it.rank == rank }
    }
}

/**
 * What a frontend declares about its own coverage: which frontend, the
 * strongest [CoverageLevel] it claims, and optional human [notes].
 *
 * The interface lives in the SPI because [PreviewFrontend.coverage] returns
 * it and package boundaries forbid `spi` from depending on `coverage`. The
 * coverage module provides the rich descriptor/report types implementing
 * this contract; [SimpleCoverageDescriptor] covers frontends that only need
 * the declaration.
 */
public interface CoverageDescriptor {
    public val frontendId: FrontendId
    public val level: CoverageLevel
    public val notes: String? get() = null
}

/**
 * Minimal [CoverageDescriptor] for frontends without a coverage report yet.
 * The default level is [CoverageLevel.UNPROVEN]: declaring a descriptor is
 * not evidence, so it must not default to a proven level.
 */
public data class SimpleCoverageDescriptor(
    override val frontendId: FrontendId,
    override val level: CoverageLevel = CoverageLevel.UNPROVEN,
    override val notes: String? = null,
) : CoverageDescriptor

/**
 * A stateful evaluation context for one frontend.
 *
 * A session owns whatever state survives between evaluations — remembered
 * values, scroll positions, input state — so [dispatch] can apply an action
 * and re-evaluate against the mutated state, exactly like interacting with
 * the real UI. Sessions are not thread-safe unless the implementation says
 * so; hosts confine a session to one thread or synchronize externally.
 *
 * Failures of the *source* (parse errors, unknown components, budget
 * overruns, unknown action ids) are returned as [PreviewResult.Failure],
 * never thrown. Throwing is reserved for host bugs and use-after-[close].
 */
public interface PreviewSession : AutoCloseable {
    public val frontendId: FrontendId

    /** Evaluates [request] against the session's current state. */
    public fun evaluate(request: PreviewRequest): PreviewResult

    /**
     * Applies the action with [actionId] (from the last result's
     * `PreviewMeta.actionIds`) and returns the re-evaluated tree. An unknown
     * id is a [PreviewResult.Failure] with code `spi.unknown-action`.
     */
    public fun dispatch(actionId: String): PreviewResult

    /** Releases session state. Idempotent; the session is unusable afterwards. */
    override fun close()
}

/**
 * A preview frontend: turns source text of one language/format into the
 * unified IR. Implementations are registered in a [FrontendRegistry];
 * hosts depend on this interface only, never on a concrete frontend.
 *
 * Implementations must be safe to share across threads for [createSession]
 * and [coverage]; per-evaluation state belongs in the [PreviewSession].
 */
public interface PreviewFrontend {
    public val id: FrontendId

    /** Human-readable name for pickers and settings, e.g. `Android XML`. */
    public val displayName: String

    /**
     * File extensions this frontend claims, lowercase without the dot,
     * e.g. `setOf("xml")` or `setOf("kt", "kts")`. Used by
     * [FrontendRegistry.byExtension] to route files.
     */
    public val fileExtensions: Set<String>

    /** Creates a fresh, independent session. Caller owns and closes it. */
    public fun createSession(): PreviewSession

    /** This frontend's coverage declaration; see [CoverageDescriptor]. */
    public fun coverage(): CoverageDescriptor
}

/**
 * One-shot evaluation: creates a session, evaluates, closes it. The
 * repeated create/use/close dance every host used to write by hand.
 * Use [createSession] directly when actions must be dispatched afterwards.
 */
public fun PreviewFrontend.evaluateOnce(request: PreviewRequest): PreviewResult =
    createSession().use { it.evaluate(request) }
