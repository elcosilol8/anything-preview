package dev.rotalexdev.anything.preview.platform.expansion.quickfix.core

import dev.rotalexdev.anything.preview.platform.DocumentId
import dev.rotalexdev.anything.preview.platform.DocumentSnapshot
import dev.rotalexdev.anything.preview.platform.QuickFix
import dev.rotalexdev.anything.preview.platform.TextEdit
import dev.rotalexdev.anything.preview.platform.TextRange
import dev.rotalexdev.anything.preview.platform.WorkspaceEdit

/**
 * Applies catalog rules to documents and builds atomic workspace edits.
 *
 * Regex replacement supports `$1`..`$9` group references and `$$` for a
 * literal dollar sign, implemented manually so catalog replacements never
 * depend on platform replacement-string quirks.
 */
public object RuleEngine {
    public fun find(rule: RuleSpec, fileName: String, text: String): RuleFinding {
        val conditionMet = rule.appliesToFile(fileName) && rule.match.condition.evaluate(fileName, text)
        if (!conditionMet) return RuleFinding(rule.id, fileName, 0, null, conditionMet = false)
        val matches = rule.match.regex().findAll(text).take(rule.transform.maxMatches).toList()
        val first = matches.firstOrNull()?.let { TextRange(it.range.first, it.range.last + 1) }
        return RuleFinding(rule.id, fileName, matches.size, first, conditionMet = true)
    }

    /** Text after applying [rule] once; unchanged when not applicable. */
    public fun applyToText(rule: RuleSpec, fileName: String, text: String): String {
        if (!find(rule, fileName, text).isApplicable) return text
        return when (rule.transform.kind) {
            TransformKind.REGEX_REPLACE -> regexReplace(rule, text)
            TransformKind.DELETE_MATCHING_LINES -> deleteMatchingLines(rule, text)
            TransformKind.INSERT_LINE_BEFORE -> insertLine(rule, text, before = true)
            TransformKind.INSERT_LINE_AFTER -> insertLine(rule, text, before = false)
            TransformKind.SORT_MATCHING_LINES -> sortMatchingLines(rule, text)
            TransformKind.TRIM_TRAILING_WHITESPACE ->
                text.split("\n").joinToString("\n") { it.trimEnd() }
            TransformKind.ENSURE_FINAL_NEWLINE -> if (text.endsWith("\n")) text else text + "\n"
            TransformKind.COLLAPSE_BLANK_LINES -> collapseBlankLines(text)
        }
    }

    private fun regexReplace(rule: RuleSpec, text: String): String {
        val regex = rule.match.regex()
        val builder = StringBuilder()
        var cursor = 0
        var applied = 0
        for (match in regex.findAll(text)) {
            if (applied >= rule.transform.maxMatches) break
            builder.append(text, cursor, match.range.first)
            builder.append(expandReplacement(rule.transform.replacement, match))
            cursor = match.range.last + 1
            applied++
        }
        builder.append(text, cursor, text.length)
        return builder.toString()
    }

    public fun expandReplacement(template: String, match: MatchResult): String {
        val builder = StringBuilder()
        var index = 0
        while (index < template.length) {
            val ch = template[index]
            if (ch == '$' && index + 1 < template.length) {
                val next = template[index + 1]
                when {
                    next == '$' -> {
                        builder.append('$')
                        index += 2
                    }
                    next.isDigit() -> {
                        val group = next.digitToInt()
                        builder.append(if (group < match.groups.size) match.groups[group]?.value ?: "" else "")
                        index += 2
                    }
                    else -> {
                        builder.append(ch)
                        index++
                    }
                }
            } else {
                builder.append(ch)
                index++
            }
        }
        return builder.toString()
    }

    private fun deleteMatchingLines(rule: RuleSpec, text: String): String {
        val regex = rule.match.regex()
        var deleted = 0
        return text.split("\n").filter { line ->
            val matches = regex.containsMatchIn(line)
            if (matches && deleted < rule.transform.maxMatches) {
                deleted++
                false
            } else {
                true
            }
        }.joinToString("\n")
    }

    private fun insertLine(rule: RuleSpec, text: String, before: Boolean): String {
        val regex = rule.match.regex()
        val output = mutableListOf<String>()
        var inserted = 0
        for (line in text.split("\n")) {
            val matches = regex.containsMatchIn(line) && inserted < rule.transform.maxMatches
            if (matches && before) {
                output += rule.transform.replacement
                inserted++
            }
            output += line
            if (matches && !before) {
                output += rule.transform.replacement
                inserted++
            }
        }
        return output.joinToString("\n")
    }

    private fun sortMatchingLines(rule: RuleSpec, text: String): String {
        val regex = rule.match.regex()
        val lines = text.split("\n").toMutableList()
        var index = 0
        while (index < lines.size) {
            if (!regex.containsMatchIn(lines[index])) {
                index++
                continue
            }
            var end = index
            while (end < lines.size && regex.containsMatchIn(lines[end])) end++
            val sorted = lines.subList(index, end).sorted()
            for (cursor in index until end) lines[cursor] = sorted[cursor - index]
            index = end
        }
        return lines.joinToString("\n")
    }

    private fun collapseBlankLines(text: String): String {
        val output = mutableListOf<String>()
        var blankRun = 0
        for (line in text.split("\n")) {
            if (line.isBlank()) {
                blankRun++
                if (blankRun <= 1) output += ""
            } else {
                blankRun = 0
                output += line
            }
        }
        return output.joinToString("\n")
    }

    /**
     * Builds a [WorkspaceEdit] applying [rule] to every document it
     * matches. Each document gets one whole-range edit computed from the
     * fresh snapshot, with base versions pinned so stale application is
     * rejected by [WorkspaceEdit.validate].
     */
    public fun workspaceEdit(rule: RuleSpec, documents: Map<DocumentId, DocumentSnapshot>): WorkspaceEdit {
        val edits = mutableMapOf<DocumentId, List<TextEdit>>()
        val versions = mutableMapOf<DocumentId, Long>()
        for ((id, snapshot) in documents) {
            val updated = applyToText(rule, id.value, snapshot.text)
            if (updated != snapshot.text) {
                edits[id] = listOf(TextEdit.replace(TextRange(0, snapshot.length), updated))
                versions[id] = snapshot.version
            }
        }
        return WorkspaceEdit(textEdits = edits, baseVersions = versions)
    }

    /** Converts a catalog rule into the platform [QuickFix] for one context. */
    public fun quickFix(rule: RuleSpec, documents: Map<DocumentId, DocumentSnapshot>): QuickFix? {
        val edit = workspaceEdit(rule, documents)
        if (edit.isEmpty) return null
        return QuickFix(
            id = rule.id,
            title = rule.title,
            edit = edit,
            kind = rule.identity.kind,
            diagnosticCode = rule.identity.diagnosticCode,
            isPreferred = rule.safety.level == SafetyLevel.SAFE && rule.safety.priority >= 80,
        )
    }

    /** True when applying the rule to its own output changes nothing. */
    public fun isIdempotentOn(rule: RuleSpec, fileName: String, text: String): Boolean {
        val once = applyToText(rule, fileName, text)
        return applyToText(rule, fileName, once) == once
    }

    /** Verifies the catalog example exactly. */
    public fun verifyExample(rule: RuleSpec): Boolean =
        applyToText(rule, rule.example.fileName, rule.example.before) == rule.example.after

    /**
     * Applies several rules in priority order, re-evaluating each against
     * the fresh text produced by the previous one. Returns the final
     * documents and the ids that actually changed something.
     */
    public fun applyBatch(
        rules: List<RuleSpec>,
        documents: Map<DocumentId, DocumentSnapshot>,
        maxSafety: SafetyLevel = SafetyLevel.REVIEW,
    ): Pair<Map<DocumentId, DocumentSnapshot>, List<String>> {
        var current = documents
        val applied = mutableListOf<String>()
        val ordered = rules
            .filter { it.safety.level.ordinal <= maxSafety.ordinal }
            .sortedWith(compareByDescending<RuleSpec> { it.safety.priority }.thenBy { it.id })
        for (rule in ordered) {
            val edit = workspaceEdit(rule, current)
            if (edit.isEmpty) continue
            current = edit.applyTo(current)
            applied += rule.id
        }
        return current to applied
    }

    /**
     * Rules whose match ranges overlap on the same document; applying both
     * from the same base snapshot would conflict, so batches must sequence
     * them (which [applyBatch] does) or pick one.
     */
    public fun conflicts(
        rules: List<RuleSpec>,
        documents: Map<DocumentId, DocumentSnapshot>,
    ): List<Pair<String, String>> {
        val rangesByRule = rules.associate { rule ->
            rule.id to documents.flatMap { (id, snapshot) ->
                if (!rule.appliesToFile(id.value)) {
                    emptyList()
                } else {
                    rule.match.regex().findAll(snapshot.text)
                        .map { match -> id to TextRange(match.range.first, match.range.last + 1) }
                        .toList()
                }
            }
        }
        val result = mutableListOf<Pair<String, String>>()
        val ids = rules.map { it.id }.sorted()
        for (i in ids.indices) {
            for (j in i + 1 until ids.size) {
                val left = rangesByRule[ids[i]] ?: emptyList()
                val right = rangesByRule[ids[j]] ?: emptyList()
                val overlaps = left.any { (leftId, leftRange) ->
                    right.any { (rightId, rightRange) ->
                        leftId == rightId && leftRange.overlaps(rightRange)
                    }
                }
                if (overlaps) result += ids[i] to ids[j]
            }
        }
        return result
    }

    /** Inverse edit that restores [before] from the state after [edit]. */
    public fun invert(before: Map<DocumentId, DocumentSnapshot>, edit: WorkspaceEdit): WorkspaceEdit {
        val after = edit.applyTo(before)
        val edits = mutableMapOf<DocumentId, List<TextEdit>>()
        val versions = mutableMapOf<DocumentId, Long>()
        for ((id, snapshot) in after) {
            val original = before[id] ?: continue
            if (original.text != snapshot.text) {
                edits[id] = listOf(TextEdit.replace(TextRange(0, snapshot.length), original.text))
                versions[id] = snapshot.version
            }
        }
        return WorkspaceEdit(textEdits = edits, baseVersions = versions)
    }
}

/** Registry over catalog rules with profile filtering. */
public class RuleRegistry(rules: List<RuleSpec>) {
    private val all: List<RuleSpec> = rules.sortedWith(
        compareByDescending<RuleSpec> { it.safety.priority }.thenBy { it.id },
    )
    private val byId: Map<String, RuleSpec> = rules.associateBy { it.id }

    init {
        val duplicates = rules.groupBy { it.id }.filterValues { it.size > 1 }.keys
        require(duplicates.isEmpty()) { "duplicate rule ids: $duplicates" }
    }

    public fun rules(): List<RuleSpec> = all
    public fun ids(): List<String> = all.map { it.id }
    public fun byId(id: String): RuleSpec? = byId[id]
    public fun byCategory(category: RuleCategory): List<RuleSpec> = all.filter { it.identity.category == category }

    public fun byTag(tag: String): List<RuleSpec> = all.filter { tag in it.identity.tags }

    public fun forFile(fileName: String): List<RuleSpec> = all.filter { it.appliesToFile(fileName) }

    public fun forDiagnostic(code: String): List<RuleSpec> = all.filter { it.identity.diagnosticCode == code }

    public fun safeRules(): List<RuleSpec> = all.filter { it.safety.level == SafetyLevel.SAFE }

    public fun validateAll(): List<String> = all.flatMap { it.validate() }

    public fun verifyAllExamples(): List<String> = all.filter { !RuleEngine.verifyExample(it) }.map { it.id }

    /** Applicable rules for one document, best first. */
    public fun applicable(fileName: String, text: String): List<Pair<RuleSpec, RuleFinding>> = forFile(fileName)
        .map { rule -> rule to RuleEngine.find(rule, fileName, text) }
        .filter { it.second.isApplicable }

    public fun summary(): String = RuleCategory.entries.joinToString("\n") { category ->
        "$category: ${byCategory(category).size} rules"
    } + "\ntotal: ${all.size} rules"
}
