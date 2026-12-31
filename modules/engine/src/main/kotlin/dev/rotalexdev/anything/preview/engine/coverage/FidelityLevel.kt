package dev.rotalexdev.anything.preview.engine.coverage

/**
 * Fidelity levels of proposal 0 (honest coverage).
 *
 * A surface entry is never just "supported": it is proven, by a test against
 * an oracle, up to exactly one of these levels. The levels are ordered, but
 * the order is a claim-strength order, not a promise that a higher level was
 * measured the same way: L3 (interaction) and L5 (semantics) can in principle
 * be proven for an entry whose paint (L2) is still off. The registry therefore
 * stores evidence per level and only derives "at least Lx" from evidence whose
 * level is >= x **and** whose check actually subsumes the lower check; see
 * [subsumes].
 */
public enum class FidelityLevel(public val rank: Int, public val title: String, public val criterion: String) {
    L0_PARSE(0, "parse", "Parses / evaluates without error and produces a node."),
    L1_LAYOUT(1, "layout", "Bounds match the oracle within +/-1 px on every edge."),
    L2_PAINT(2, "paint", "Pixels match the oracle within the declared SSIM / pixel threshold."),
    L3_INTERACTION(3, "interaction", "Click / scroll / focus change state like the real renderer."),
    L4_TIME(4, "time", "Animation seek(t) is deterministic and matches the oracle frame by frame."),
    L5_SEMANTICS(5, "semantics", "Accessibility / semantics tree is equivalent to the oracle's."),
    ;

    public val code: String get() = "L$rank"

    /**
     * Whether passing evidence at this level also proves [other].
     *
     * Layout evidence implies parse (a bounds comparison needs a tree), paint
     * implies layout and parse (pixel comparison over misplaced bounds is
     * meaningless, so the differential runner checks bounds first), and time
     * implies paint at the sampled instants. Interaction and semantics imply
     * parse only: a clickable node can be perfectly clickable and badly
     * painted, and claiming L2 from an L3 test would be exactly the kind of
     * inflated number this package exists to prevent.
     */
    public fun subsumes(other: FidelityLevel): Boolean = when (this) {
        L0_PARSE -> other == L0_PARSE
        L1_LAYOUT -> other.rank <= L1_LAYOUT.rank
        L2_PAINT -> other.rank <= L2_PAINT.rank
        L3_INTERACTION -> other == L0_PARSE || other == L3_INTERACTION
        L4_TIME -> other.rank <= L2_PAINT.rank || other == L4_TIME
        L5_SEMANTICS -> other == L0_PARSE || other == L5_SEMANTICS
    }

    public companion object {
        public fun fromRank(rank: Int): FidelityLevel? = entries.firstOrNull { it.rank == rank }

        public fun parse(code: String): FidelityLevel? =
            entries.firstOrNull { it.code.equals(code.trim(), ignoreCase = true) }
    }
}
