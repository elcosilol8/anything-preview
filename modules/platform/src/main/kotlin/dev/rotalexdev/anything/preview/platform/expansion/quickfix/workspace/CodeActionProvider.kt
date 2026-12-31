package dev.rotalexdev.anything.preview.platform.expansion.quickfix.workspace

import dev.rotalexdev.anything.preview.platform.Diagnostic
import dev.rotalexdev.anything.preview.platform.DocumentId
import dev.rotalexdev.anything.preview.platform.DocumentSnapshot
import dev.rotalexdev.anything.preview.platform.QuickFix
import dev.rotalexdev.anything.preview.platform.QuickFixContext
import dev.rotalexdev.anything.preview.platform.QuickFixKind
import dev.rotalexdev.anything.preview.platform.QuickFixProvider
import dev.rotalexdev.anything.preview.platform.WorkspaceEdit
import dev.rotalexdev.anything.preview.platform.expansion.quickfix.core.RuleEngine
import dev.rotalexdev.anything.preview.platform.expansion.quickfix.core.RuleRegistry
import dev.rotalexdev.anything.preview.platform.expansion.quickfix.core.SafetyLevel

/**
 * Bridges diagnostics to catalog rules: given the diagnostics of one
 * document plus the whole workspace, it offers the matching quick fixes
 * (by diagnostic code first, then by applicability), plus source actions
 * such as organize-imports and fix-all-safe. Implements the platform
 * [QuickFixProvider] contract so hosts can register it directly.
 */
public class CatalogCodeActionProvider(
    private val registry: RuleRegistry,
    private val documents: () -> Map<DocumentId, DocumentSnapshot>,
    private val maxSafety: SafetyLevel = SafetyLevel.REVIEW,
) : QuickFixProvider {
    override fun provide(context: QuickFixContext): List<QuickFix> {
        val workspace = documents()
        val snapshot = workspace[context.snapshot.id] ?: context.snapshot
        val fixes = mutableListOf<QuickFix>()
        val offered = mutableSetOf<String>()
        for (diagnostic in context.diagnostics) {
            for (fix in fixesForDiagnostic(diagnostic, workspace)) {
                if (offered.add(fix.id)) fixes += fix
            }
        }
        for (rule in registry.forFile(snapshot.id.value)) {
            if (rule.id in offered) continue
            if (rule.safety.level.ordinal > maxSafety.ordinal) continue
            if (!RuleEngine.find(rule, snapshot.id.value, snapshot.text).isApplicable) continue
            RuleEngine.quickFix(rule, workspace)?.let { fix ->
                if (offered.add(fix.id)) fixes += fix
            }
        }
        fixes += sourceActions(snapshot, workspace)
        return fixes.sortedWith(
            compareByDescending<QuickFix> { it.isPreferred }
                .thenBy { it.kind.ordinal }
                .thenBy { it.title.lowercase() }
                .thenBy { it.id },
        )
    }

    public fun fixesForDiagnostic(
        diagnostic: Diagnostic,
        workspace: Map<DocumentId, DocumentSnapshot>,
    ): List<QuickFix> {
        val byCode = registry.forDiagnostic(diagnostic.code)
        val candidates = byCode.ifEmpty {
            registry.rules().filter { rule -> rule.id == diagnostic.code }
        }
        return candidates
            .filter { it.safety.level.ordinal <= maxSafety.ordinal }
            .mapNotNull { rule -> RuleEngine.quickFix(rule, workspace) }
    }

    private fun sourceActions(
        snapshot: DocumentSnapshot,
        workspace: Map<DocumentId, DocumentSnapshot>,
    ): List<QuickFix> {
        val actions = mutableListOf<QuickFix>()
        val organize = RefactorPlanner.organizeImports(snapshot)
        if (!organize.isEmpty) {
            actions += QuickFix(
                id = "source.organize-imports",
                title = "Organize imports",
                edit = organize,
                kind = QuickFixKind.SOURCE_ACTION,
            )
        }
        val unused = RefactorPlanner.removeUnusedImports(snapshot)
        if (!unused.isEmpty) {
            actions += QuickFix(
                id = "source.remove-unused-imports",
                title = "Remove unused imports",
                edit = unused,
                kind = QuickFixKind.SOURCE_ACTION,
            )
        }
        val fixAll = fixAllSafe(workspace)
        if (!fixAll.isEmpty) {
            actions += QuickFix(
                id = "source.fix-all-safe",
                title = "Fix all safe issues in workspace",
                edit = fixAll,
                kind = QuickFixKind.SOURCE_ACTION,
            )
        }
        return actions
    }

    /**
     * One atomic edit applying every SAFE rule that matches, computed by
     * sequencing rules over fresh snapshots and diffing against the base.
     */
    public fun fixAllSafe(workspace: Map<DocumentId, DocumentSnapshot>): WorkspaceEdit {
        val plan = BatchPlanner.plan(registry, RuleProfile.SAFE_ONLY)
        val (after, report) = BatchPlanner.applyToFixpoint(plan, workspace)
        if (report.appliedRuleIds.isEmpty()) return WorkspaceEdit.EMPTY
        val edits = mutableMapOf<DocumentId, List<dev.rotalexdev.anything.preview.platform.TextEdit>>()
        val versions = mutableMapOf<DocumentId, Long>()
        for ((id, snapshot) in workspace) {
            val updated = after[id] ?: continue
            if (updated.text != snapshot.text) {
                edits[id] = listOf(
                    dev.rotalexdev.anything.preview.platform.TextEdit.replace(
                        dev.rotalexdev.anything.preview.platform.TextRange(0, snapshot.length),
                        updated.text,
                    ),
                )
                versions[id] = snapshot.version
            }
        }
        return WorkspaceEdit(textEdits = edits, baseVersions = versions)
    }

    /** Preferred fix for one diagnostic, for the lightbulb default action. */
    public fun preferredFix(diagnostic: Diagnostic, workspace: Map<DocumentId, DocumentSnapshot>): QuickFix? =
        fixesForDiagnostic(diagnostic, workspace)
            .sortedWith(
                compareByDescending<QuickFix> { it.isPreferred }.thenBy { it.title.lowercase() },
            )
            .firstOrNull()
}
