package dev.rotalexdev.anything.preview.engine.coverage

import dev.rotalexdev.anything.preview.unified.coverage.CoverageLevel
import dev.rotalexdev.anything.preview.unified.coverage.OracleKind as UnifiedOracleKind

/**
 * Fidelity levels of proposal 0 (honest coverage), UNPROVEN plus L0..L5.
 *
 * This is a typealias, not a copy: the single definition lives in unified
 * coverage ([CoverageLevel]) and engine code keeps its historical name.
 * Entries, ranks, codes, `subsumes`, `parse`/`fromRank` and the
 * external-oracle rule are exactly the unified ones, so an engine
 * `FidelityLevel.L1_LAYOUT` and a unified `CoverageLevel.L1_LAYOUT` are
 * the same value, not two vocabularies that can drift.
 *
 * Note this is unrelated to `engine.packs.FidelityLevel`, the pack
 * model's declared-coverage enum, which remains a separate type.
 */
public typealias FidelityLevel = CoverageLevel

/** What evidence was compared against; see unified coverage for the rule. */
public typealias OracleKind = UnifiedOracleKind
