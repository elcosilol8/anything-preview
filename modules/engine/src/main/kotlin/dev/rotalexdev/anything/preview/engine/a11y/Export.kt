package dev.rotalexdev.anything.preview.engine.a11y

/*
 * Export, diff and audit for semantics trees: the L5 evidence surface.
 * Dump/JSON feed golden tests; the audit encodes the checks a preview can
 * run without a device (labels, touch targets, contrast when colors are
 * known, duplicate names).
 */

public fun SemanticsNode.dump(indent: String = ""): String {
    val out = StringBuilder()
    fun visit(node: SemanticsNode, depth: Int) {
        out.append(indent).append("  ".repeat(depth))
        out.append(node.role.name).append(" id=").append(node.id)
        node.accessibleName?.let { out.append(" name=\"").append(it).append('"') }
        if (node.actions.isNotEmpty()) {
            out.append(" actions=[").append(node.actions.joinToString(",") { it.name }).append(']')
        }
        val state = node.state
        val flags = mutableListOf<String>()
        if (!state.enabled) flags += "disabled"
        if (state.focused) flags += "focused"
        if (state.pressed) flags += "pressed"
        state.checked?.let { flags += "checked=$it" }
        if (state.selected) flags += "selected"
        state.expanded?.let { flags += "expanded=$it" }
        if (flags.isNotEmpty()) out.append(" {").append(flags.joinToString(" ")).append('}')
        out.append(" bounds=[").append(node.bounds.left).append(',').append(node.bounds.top)
            .append(' ').append(node.bounds.width).append('x').append(node.bounds.height).append(']')
        out.appendLine()
        node.children.forEach { visit(it, depth + 1) }
    }
    visit(this, 0)
    return out.toString().trimEnd()
}

/** JSON export (hand-rolled; the engine has zero dependencies). */
public fun SemanticsNode.toJson(pretty: Boolean = true): String {
    val out = StringBuilder()
    fun esc(text: String): String = buildString {
        for (char in text) {
            when (char) {
                '"' -> append("\\\"")
                '\\' -> append("\\\\")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> if (char.code < 0x20) append("\\u%04x".format(char.code)) else append(char)
            }
        }
    }
    fun visit(node: SemanticsNode, depth: Int) {
        val pad = if (pretty) "  ".repeat(depth) else ""
        val innerPad = if (pretty) "  ".repeat(depth + 1) else ""
        val newline = if (pretty) "\n" else ""
        out.append('{').append(newline)
        val fields = mutableListOf<String>()
        fields += "\"id\":\"${esc(node.id)}\""
        fields += "\"role\":\"${node.role.name}\""
        node.accessibleName?.let { fields += "\"name\":\"${esc(it)}\"" }
        node.text?.let { fields += "\"text\":\"${esc(it)}\"" }
        fields += "\"bounds\":[${node.bounds.left},${node.bounds.top}," +
            "${node.bounds.width},${node.bounds.height}]"
        if (node.actions.isNotEmpty()) {
            fields += "\"actions\":[${node.actions.joinToString(",") { "\"${it.name}\"" }}]"
        }
        node.state.checked?.let { fields += "\"checked\":$it" }
        if (!node.state.enabled) fields += "\"enabled\":false"
        out.append(innerPad).append(fields.joinToString(",$newline$innerPad"))
        if (node.children.isNotEmpty()) {
            out.append(',').append(newline).append(innerPad).append("\"children\":[")
            node.children.forEachIndexed { index, child ->
                if (index > 0) out.append(',')
                out.append(newline).append(innerPad)
                visit(child, depth + 2)
            }
            out.append(newline).append(innerPad).append(']')
        }
        out.append(newline).append(pad).append('}')
    }
    visit(this, 0)
    return out.toString()
}

public enum class AuditSeverity { ERROR, WARNING }

public data class AuditFinding(
    public val nodeId: String,
    public val rule: String,
    public val severity: AuditSeverity,
    public val message: String,
)

public data class AuditReport(public val findings: List<AuditFinding>) {
    public val errors: List<AuditFinding> get() = findings.filter { it.severity == AuditSeverity.ERROR }
    public val warnings: List<AuditFinding> get() = findings.filter { it.severity == AuditSeverity.WARNING }
    public val passed: Boolean get() = errors.isEmpty()

    public fun render(): String {
        if (findings.isEmpty()) return "a11y audit: no findings"
        return findings.joinToString("\n") {
            "[${it.severity}] ${it.rule} node=${it.nodeId}: ${it.message}"
        }
    }
}

/**
 * Static accessibility audit. [density] converts the 48dp minimum touch
 * target to px; [minContrast] is the WCAG AA ratio for normal text.
 */
public fun auditSemantics(
    root: SemanticsNode,
    density: Float = 1f,
    minTouchTargetDp: Float = 48f,
    minContrast: Float = 4.5f,
): AuditReport {
    val findings = mutableListOf<AuditFinding>()
    val minTargetPx = minTouchTargetDp * density
    val merged = root.merged() ?: root
    val nodes = merged.flatten()
    for (node in nodes) {
        auditNode(node, minTargetPx, minContrast, findings)
    }
    auditDuplicateNames(nodes, findings)
    return AuditReport(findings)
}

private fun auditNode(
    node: SemanticsNode,
    minTargetPx: Float,
    minContrast: Float,
    findings: MutableList<AuditFinding>,
) {
    val interactive = node.actions.isNotEmpty() || node.focusable
    if (interactive && node.accessibleName.isNullOrBlank() && node.role != Role.SLIDER) {
        findings += AuditFinding(
            node.id,
            "missing-label",
            AuditSeverity.ERROR,
            "interactive ${node.role} has no accessible name",
        )
    }
    if (node.role == Role.IMAGE && node.accessibleName.isNullOrBlank() && node.isImportant) {
        findings += AuditFinding(
            node.id,
            "image-no-description",
            AuditSeverity.WARNING,
            "image has no content description (mark decorative or describe it)",
        )
    }
    if (node.isClickable &&
        !node.bounds.isEmpty &&
        (node.bounds.width < minTargetPx || node.bounds.height < minTargetPx)
    ) {
        findings += AuditFinding(
            node.id,
            "touch-target",
            AuditSeverity.WARNING,
            "clickable size ${node.bounds.width}x${node.bounds.height}px is below " +
                "${minTargetPx}px minimum touch target",
        )
    }
    if ((node.heading || node.role == Role.HEADING) && node.accessibleName.isNullOrBlank()) {
        findings += AuditFinding(
            node.id,
            "empty-heading",
            AuditSeverity.ERROR,
            "heading without text breaks heading navigation",
        )
    }
    val foreground = node.foreground
    val background = node.background
    if (foreground != null && background != null && node.accessibleName != null) {
        val ratio = foreground.contrastRatio(background)
        if (ratio < minContrast) {
            findings += AuditFinding(
                node.id,
                "contrast",
                AuditSeverity.WARNING,
                "contrast %.2f:1 is below %.1f:1".format(ratio, minContrast),
            )
        }
    }
    if (node.state.password &&
        node.text != null &&
        node.contentDescription != null &&
        node.contentDescription.contains(node.text)
    ) {
        findings += AuditFinding(
            node.id,
            "password-leak",
            AuditSeverity.ERROR,
            "password text appears in the content description",
        )
    }
    if (node.focusable && !node.isImportant) {
        findings += AuditFinding(
            node.id,
            "focusable-not-important",
            AuditSeverity.WARNING,
            "focusable node is not important for accessibility",
        )
    }
}

private fun auditDuplicateNames(nodes: List<SemanticsNode>, findings: MutableList<AuditFinding>) {
    val byName = nodes
        .filter { it.isClickable && !it.accessibleName.isNullOrBlank() }
        .groupBy { it.accessibleName!!.lowercase() }
    for ((name, group) in byName) {
        if (group.size > 1) {
            for (node in group) {
                findings += AuditFinding(
                    node.id,
                    "duplicate-name",
                    AuditSeverity.WARNING,
                    "${group.size} clickable nodes share the name \"$name\"",
                )
            }
        }
    }
}

/** One difference between two semantics trees, keyed by node id. */
public sealed interface SemanticsDiff {
    public val nodeId: String

    public data class Added(override val nodeId: String, public val role: Role) : SemanticsDiff
    public data class Removed(override val nodeId: String, public val role: Role) : SemanticsDiff
    public data class Changed(
        override val nodeId: String,
        public val field: String,
        public val before: String?,
        public val after: String?,
    ) : SemanticsDiff
}

public fun diffSemantics(before: SemanticsNode, after: SemanticsNode): List<SemanticsDiff> {
    val beforeById = before.flatten().associateBy { it.id }
    val afterById = after.flatten().associateBy { it.id }
    val diffs = mutableListOf<SemanticsDiff>()
    for ((id, node) in afterById) {
        val old = beforeById[id]
        if (old == null) {
            diffs += SemanticsDiff.Added(id, node.role)
            continue
        }
        if (old.accessibleName != node.accessibleName) {
            diffs += SemanticsDiff.Changed(id, "name", old.accessibleName, node.accessibleName)
        }
        if (old.role != node.role) {
            diffs += SemanticsDiff.Changed(id, "role", old.role.name, node.role.name)
        }
        if (old.actions != node.actions) {
            diffs += SemanticsDiff.Changed(
                id,
                "actions",
                old.actions.joinToString(",") { it.name },
                node.actions.joinToString(",") { it.name },
            )
        }
        if (old.state.checked != node.state.checked) {
            diffs += SemanticsDiff.Changed(
                id,
                "checked",
                old.state.checked?.toString(),
                node.state.checked?.toString(),
            )
        }
        if (old.state.enabled != node.state.enabled) {
            diffs += SemanticsDiff.Changed(
                id,
                "enabled",
                old.state.enabled.toString(),
                node.state.enabled.toString(),
            )
        }
        if (old.bounds != node.bounds) {
            diffs += SemanticsDiff.Changed(id, "bounds", old.bounds.toString(), node.bounds.toString())
        }
    }
    for ((id, node) in beforeById) {
        if (id !in afterById) diffs += SemanticsDiff.Removed(id, node.role)
    }
    return diffs
}
