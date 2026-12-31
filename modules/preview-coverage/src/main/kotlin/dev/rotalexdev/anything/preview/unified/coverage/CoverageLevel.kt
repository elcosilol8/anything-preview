package dev.rotalexdev.anything.preview.unified.coverage

/**
 * Fidelity levels a coverage entry can be proven to, L0 through L5.
 *
 * An entry is never just "supported": it is proven, by a test compared
 * against an oracle (see [OracleEvidence]), up to exactly the levels its
 * evidence covers. The levels are ordered by claim strength, but the order
 * is not a promise that a higher level was measured the same way as a lower
 * one: interaction (L3) and semantics (L5) can be proven for an entry whose
 * paint (L2) is still wrong. [subsumes] encodes which proofs actually imply
 * which other proofs; reports must derive "at least Lx" only through it.
 *
 * These levels intentionally mirror `engine.coverage.FidelityLevel`, the
 * vocabulary the disconnected engine already uses, so migrating that code
 * onto the unified packages is a rename, not a redefinition. The unified
 * package does not import the engine (package boundary, see
 * `docs/unificacion.md`); once the engine is migrated, its copy should be
 * deleted in favour of this one.
 */
public enum class CoverageLevel(public val rank: Int, public val title: String, public val criterion: String) {
    L0_PARSE(0, "parse", "Parses / evaluates without error and produces a node."),
    L1_LAYOUT(1, "layout", "Bounds match the oracle within +/-1 px on every edge."),
    L2_PAINT(2, "paint", "Pixels match the oracle within the declared SSIM / pixel threshold."),
    L3_INTERACTION(3, "interaction", "Click / scroll / focus change state like the real renderer."),
    L4_TIME(4, "time", "Animation seek(t) is deterministic and matches the oracle frame by frame."),
    L5_SEMANTICS(5, "semantics", "Accessibility / semantics tree is equivalent to the oracle's."),
    ;

    /** Short code used in reports, e.g. `L2`. */
    public val code: String get() = "L$rank"

    /**
     * Whether proof at this level only counts against an external oracle.
     *
     * L0 (it parses and produces a node) can be shown by the frontend
     * itself. Every stronger claim is a claim of equivalence with the real
     * renderer, and comparing the implementation against itself or against
     * a golden snapshot of its own past output cannot prove equivalence:
     * it proves, at most, that nothing changed. See [OracleKind].
     */
    public val requiresExternalOracle: Boolean get() = rank > L0_PARSE.rank

    /**
     * Whether passing evidence at this level also proves [other].
     *
     * Layout evidence implies parse (a bounds comparison needs a tree),
     * paint implies layout and parse (pixel comparison over misplaced
     * bounds is meaningless, so a differential runner checks bounds first),
     * and time implies paint at the sampled instants. Interaction and
     * semantics imply parse only: a clickable node can be perfectly
     * clickable and badly painted, and claiming L2 from an L3 test would be
     * exactly the kind of inflated number this package exists to prevent.
     */
    public fun subsumes(other: CoverageLevel): Boolean = when (this) {
        L0_PARSE -> other == L0_PARSE
        L1_LAYOUT -> other.rank <= L1_LAYOUT.rank
        L2_PAINT -> other.rank <= L2_PAINT.rank
        L3_INTERACTION -> other == L0_PARSE || other == L3_INTERACTION
        L4_TIME -> other.rank <= L2_PAINT.rank || other == L4_TIME
        L5_SEMANTICS -> other == L0_PARSE || other == L5_SEMANTICS
    }

    public companion object {
        public fun fromRank(rank: Int): CoverageLevel? = entries.firstOrNull { it.rank == rank }

        public fun parse(code: String): CoverageLevel? =
            entries.firstOrNull { it.code.equals(code.trim(), ignoreCase = true) }
    }
}
