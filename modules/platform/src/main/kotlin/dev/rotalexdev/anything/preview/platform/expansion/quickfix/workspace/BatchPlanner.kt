package dev.rotalexdev.anything.preview.platform.expansion.quickfix.workspace

import dev.rotalexdev.anything.preview.platform.DocumentId
import dev.rotalexdev.anything.preview.platform.DocumentSnapshot
import dev.rotalexdev.anything.preview.platform.expansion.quickfix.core.RuleEngine
import dev.rotalexdev.anything.preview.platform.expansion.quickfix.core.RuleRegistry
import dev.rotalexdev.anything.preview.platform.expansion.quickfix.core.RuleSpec
import dev.rotalexdev.anything.preview.platform.expansion.quickfix.core.SafetyLevel

/**
 * Batch planning over the rule catalog: named profiles, dry-run reports,
 * per-file suppression comments (`rota-disable <rule-id>`), and a fixpoint
 * loop that reapplies rules until the workspace stops changing (bounded,
 * so non-idempotent rules cannot loop forever).
 */

public enum class RuleProfile {
    /** Only SAFE rules; suitable for unattended formatting passes. */
    SAFE_ONLY,

    /** SAFE and REVIEW rules; the interactive default. */
    STANDARD,

    /** Every rule including RISKY; explicit opt-in migrations. */
    MIGRATION,

    /** Rules that fail CI when they match, without applying anything. */
    CI_GATE,
}

public data class BatchPlan(
    public val profile: RuleProfile,
    public val rules: List<RuleSpec>,
    public val maxSafety: SafetyLevel,
)

public data class BatchReport(
    public val appliedRuleIds: List<String>,
    public val changedDocuments: Set<DocumentId>,
    public val passes: Int,
    public val remainingFindings: Int,
) {
    public fun render(): String = "applied ${appliedRuleIds.size} rule(s) in $passes pass(es), " +
        "${changedDocuments.size} document(s) changed, $remainingFindings finding(s) remain"
}

public object BatchPlanner {
    public fun plan(registry: RuleRegistry, profile: RuleProfile): BatchPlan {
        val maxSafety = when (profile) {
            RuleProfile.SAFE_ONLY, RuleProfile.CI_GATE -> SafetyLevel.SAFE
            RuleProfile.STANDARD -> SafetyLevel.REVIEW
            RuleProfile.MIGRATION -> SafetyLevel.RISKY
        }
        val rules = registry.rules().filter { it.safety.level.ordinal <= maxSafety.ordinal }
        return BatchPlan(profile, rules, maxSafety)
    }

    /** Rule ids disabled by `rota-disable` comments inside [text]. */
    public fun disabledRules(text: String): Set<String> {
        val disabled = mutableSetOf<String>()
        for (line in text.lineSequence()) {
            val match = DISABLE_REGEX.find(line) ?: continue
            disabled += match.groupValues[1].split(Regex("[,\\s]+")).filter { it.isNotBlank() }
        }
        return disabled
    }

    private val DISABLE_REGEX: Regex = Regex("rota-disable\\s+([A-Za-z0-9_.,\\s-]+)")

    /**
     * Applies the plan to a fixpoint: each pass applies every applicable
     * rule once (priority order, fresh snapshots), stopping when a pass
     * changes nothing or [maxPasses] is reached.
     */
    public fun applyToFixpoint(
        plan: BatchPlan,
        documents: Map<DocumentId, DocumentSnapshot>,
        maxPasses: Int = 5,
    ): Pair<Map<DocumentId, DocumentSnapshot>, BatchReport> {
        require(maxPasses >= 1) { "maxPasses must be >= 1" }
        var current = documents
        val applied = mutableListOf<String>()
        var passes = 0
        while (passes < maxPasses) {
            passes++
            val enabled = plan.rules.filter { rule ->
                current.values.none { snapshot -> rule.id in disabledRules(snapshot.text) }
            }
            val (next, appliedNow) = RuleEngine.applyBatch(enabled, current, plan.maxSafety)
            if (appliedNow.isEmpty()) break
            applied += appliedNow
            current = next
        }
        val changed = documents.keys.filter { id ->
            current[id]?.text != documents[id]?.text
        }.toSet()
        val remaining = countFindings(plan, current)
        return current to BatchReport(applied.distinct(), changed, passes, remaining)
    }

    /** Total applicable rule/document pairs, for CI gate reporting. */
    public fun countFindings(plan: BatchPlan, documents: Map<DocumentId, DocumentSnapshot>): Int {
        var total = 0
        for (rule in plan.rules) {
            for ((id, snapshot) in documents) {
                if (rule.id in disabledRules(snapshot.text)) continue
                if (RuleEngine.find(rule, id.value, snapshot.text).isApplicable) total++
            }
        }
        return total
    }

    /** Dry-run: which rules would fire where, without changing anything. */
    public fun dryRun(plan: BatchPlan, documents: Map<DocumentId, DocumentSnapshot>): Map<String, List<DocumentId>> {
        val result = mutableMapOf<String, MutableList<DocumentId>>()
        for (rule in plan.rules) {
            for ((id, snapshot) in documents) {
                if (rule.id in disabledRules(snapshot.text)) continue
                if (RuleEngine.find(rule, id.value, snapshot.text).isApplicable) {
                    result.getOrPut(rule.id) { mutableListOf() } += id
                }
            }
        }
        return result
    }

    public fun renderDryRun(plan: BatchPlan, documents: Map<DocumentId, DocumentSnapshot>): String {
        val findings = dryRun(plan, documents)
        if (findings.isEmpty()) return "profile ${plan.profile}: no findings"
        return findings.entries.sortedBy { it.key }.joinToString("\n") { (ruleId, docs) ->
            "$ruleId -> ${docs.joinToString(", ") { it.value }}"
        }
    }

    /** CI gate verdict: true when no SAFE rule matches anywhere. */
    public fun passesCiGate(registry: RuleRegistry, documents: Map<DocumentId, DocumentSnapshot>): Boolean =
        countFindings(plan(registry, RuleProfile.CI_GATE), documents) == 0
}
