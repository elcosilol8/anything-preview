package dev.rotalexdev.anything.preview.platform.expansion.quickfix.refactors

import dev.rotalexdev.anything.preview.platform.DocumentId
import dev.rotalexdev.anything.preview.platform.DocumentSnapshot
import dev.rotalexdev.anything.preview.platform.WorkspaceEdit
import dev.rotalexdev.anything.preview.platform.expansion.quickfix.core.SafetyLevel
import dev.rotalexdev.anything.preview.platform.expansion.quickfix.workspace.RefactorPlanner

/**
 * Structured multi-file refactor catalog.
 *
 * Unlike regex rules, these operations take typed parameters (names,
 * paths, line ranges) and delegate to [RefactorPlanner], which builds an
 * atomic [WorkspaceEdit] across every touched document. Each entry
 * declares its parameters, preconditions and safety level so a host UI
 * can render a form and a preview before applying anything.
 */

public enum class RefactorParameterKind { IDENTIFIER, PATH, TEXT, LINE_RANGE, GLOB_LIST }

public data class RefactorParameter(
    public val name: String,
    public val kind: RefactorParameterKind,
    public val description: String,
    public val required: Boolean = true,
    public val defaultValue: String = "",
)

public data class RefactorSpec(
    public val id: String,
    public val title: String,
    public val description: String,
    public val parameters: List<RefactorParameter>,
    public val safety: SafetyLevel,
    public val multiFile: Boolean,
    public val preconditions: List<String>,
) {
    init {
        require(id.isNotBlank()) { "refactor id must not be blank" }
        require(parameters.distinctBy { it.name }.size == parameters.size) {
            "duplicate parameter names in $id"
        }
    }

    public fun requiredParameters(): List<RefactorParameter> = parameters.filter { it.required }

    public fun validateArguments(arguments: Map<String, String>): List<String> {
        val problems = mutableListOf<String>()
        for (parameter in requiredParameters()) {
            val value = arguments[parameter.name]
            if (value.isNullOrBlank()) {
                problems += "$id: missing required parameter ${parameter.name}"
                continue
            }
            if (parameter.kind == RefactorParameterKind.IDENTIFIER &&
                !value.matches(Regex("[A-Za-z_$][A-Za-z0-9_$]*"))
            ) {
                problems += "$id: ${parameter.name} '$value' is not a valid identifier"
            }
            if (parameter.kind == RefactorParameterKind.LINE_RANGE &&
                !value.matches(Regex("\\d+\\.\\.\\d+"))
            ) {
                problems += "$id: ${parameter.name} '$value' must look like start..end"
            }
        }
        return problems
    }
}

private fun param(name: String, kind: RefactorParameterKind, description: String): RefactorParameter =
    RefactorParameter(name, kind, description)

public val renameSymbolRefactor: RefactorSpec = RefactorSpec(
    id = "refactor.rename-symbol",
    title = "Rename symbol across workspace",
    description = "Word-boundary rename of an identifier in every matching document.",
    parameters = listOf(
        param("oldName", RefactorParameterKind.IDENTIFIER, "Current symbol name"),
        param("newName", RefactorParameterKind.IDENTIFIER, "New symbol name"),
        param("globs", RefactorParameterKind.GLOB_LIST, "File globs to include"),
    ),
    safety = SafetyLevel.REVIEW,
    multiFile = true,
    preconditions = listOf("newName must not collide with an existing declaration"),
)

public val renameFileRefactor: RefactorSpec = RefactorSpec(
    id = "refactor.rename-file",
    title = "Rename file and references",
    description = "Renames a document and rewrites textual references to its path.",
    parameters = listOf(
        param("from", RefactorParameterKind.PATH, "Current path"),
        param("to", RefactorParameterKind.PATH, "New path"),
    ),
    safety = SafetyLevel.REVIEW,
    multiFile = true,
    preconditions = listOf("target path must not exist"),
)

public val addImportRefactor: RefactorSpec = RefactorSpec(
    id = "refactor.add-import",
    title = "Add import",
    description = "Inserts an import after the last existing import when absent.",
    parameters = listOf(
        param("document", RefactorParameterKind.PATH, "Document to edit"),
        param("importLine", RefactorParameterKind.TEXT, "Full import line"),
    ),
    safety = SafetyLevel.SAFE,
    multiFile = false,
    preconditions = listOf("import must not already be present"),
)

public val removeUnusedImportsRefactor: RefactorSpec = RefactorSpec(
    id = "refactor.remove-unused-imports",
    title = "Remove unused imports",
    description = "Deletes import lines whose imported name never appears elsewhere.",
    parameters = listOf(
        param("document", RefactorParameterKind.PATH, "Document to edit"),
    ),
    safety = SafetyLevel.SAFE,
    multiFile = false,
    preconditions = listOf("star imports are left untouched"),
)

public val organizeImportsRefactor: RefactorSpec = RefactorSpec(
    id = "refactor.organize-imports",
    title = "Organize imports",
    description = "Sorts the contiguous import block alphabetically and deduplicates it.",
    parameters = listOf(
        param("document", RefactorParameterKind.PATH, "Document to edit"),
    ),
    safety = SafetyLevel.SAFE,
    multiFile = false,
    preconditions = listOf("import block must be contiguous"),
)

public val extractVariableRefactor: RefactorSpec = RefactorSpec(
    id = "refactor.extract-variable",
    title = "Extract variable",
    description = "Replaces every occurrence of an expression with a new variable.",
    parameters = listOf(
        param("document", RefactorParameterKind.PATH, "Document to edit"),
        param("expression", RefactorParameterKind.TEXT, "Expression to extract"),
        param("variableName", RefactorParameterKind.IDENTIFIER, "New variable name"),
    ),
    safety = SafetyLevel.REVIEW,
    multiFile = false,
    preconditions = listOf("expression must be side-effect free"),
)

public val inlineVariableRefactor: RefactorSpec = RefactorSpec(
    id = "refactor.inline-variable",
    title = "Inline variable",
    description = "Replaces uses of a simple val declaration with its value.",
    parameters = listOf(
        param("document", RefactorParameterKind.PATH, "Document to edit"),
        param("variableName", RefactorParameterKind.IDENTIFIER, "Variable to inline"),
    ),
    safety = SafetyLevel.REVIEW,
    multiFile = false,
    preconditions = listOf("declaration must be a single-line val/var/let/const"),
)

public val moveLinesRefactor: RefactorSpec = RefactorSpec(
    id = "refactor.move-lines",
    title = "Move lines to another file",
    description = "Moves a line range to another document, creating it when needed.",
    parameters = listOf(
        param("from", RefactorParameterKind.PATH, "Source document"),
        param("lines", RefactorParameterKind.LINE_RANGE, "Line range, e.g. 2..5"),
        param("to", RefactorParameterKind.PATH, "Target document"),
    ),
    safety = SafetyLevel.REVIEW,
    multiFile = true,
    preconditions = listOf("line range must be inside the source document"),
)

public val allRefactorSpecs: List<RefactorSpec> = listOf(
    renameSymbolRefactor,
    renameFileRefactor,
    addImportRefactor,
    removeUnusedImportsRefactor,
    organizeImportsRefactor,
    extractVariableRefactor,
    inlineVariableRefactor,
    moveLinesRefactor,
)

/** Executes catalog refactors by id with string arguments from a host UI. */
public object RefactorExecutor {
    public fun execute(
        spec: RefactorSpec,
        arguments: Map<String, String>,
        documents: Map<DocumentId, DocumentSnapshot>,
    ): WorkspaceEdit {
        val problems = spec.validateArguments(arguments)
        require(problems.isEmpty()) { problems.joinToString("; ") }
        require(byId(spec.id) != null) { "unknown refactor ${spec.id}" }
        return workspaceRefactor(spec, arguments, documents)
            ?: documentRefactor(spec, arguments, documents)
            ?: error("unknown refactor ${spec.id}")
    }

    private fun workspaceRefactor(
        spec: RefactorSpec,
        arguments: Map<String, String>,
        documents: Map<DocumentId, DocumentSnapshot>,
    ): WorkspaceEdit? = when (spec.id) {
        renameSymbolRefactor.id -> RefactorPlanner.renameSymbol(
            documents = documents,
            oldName = arguments.getValue("oldName"),
            newName = arguments.getValue("newName"),
            globs = arguments["globs"]?.split(",")?.map { it.trim() }
                ?.filter { it.isNotEmpty() } ?: emptyList(),
        )
        renameFileRefactor.id -> RefactorPlanner.renameFile(
            documents = documents,
            from = DocumentId(arguments.getValue("from")),
            to = DocumentId(arguments.getValue("to")),
        )
        moveLinesRefactor.id -> {
            val range = arguments.getValue("lines").split("..")
            RefactorPlanner.moveLines(
                documents = documents,
                from = DocumentId(arguments.getValue("from")),
                lineRange = range[0].toInt()..range[1].toInt(),
                to = DocumentId(arguments.getValue("to")),
            )
        }
        else -> null
    }

    private fun documentRefactor(
        spec: RefactorSpec,
        arguments: Map<String, String>,
        documents: Map<DocumentId, DocumentSnapshot>,
    ): WorkspaceEdit? {
        val snapshot = document(documents, arguments) ?: return WorkspaceEdit.EMPTY
        return when (spec.id) {
            addImportRefactor.id ->
                RefactorPlanner.addImport(snapshot, arguments.getValue("importLine"))
            removeUnusedImportsRefactor.id -> RefactorPlanner.removeUnusedImports(snapshot)
            organizeImportsRefactor.id -> RefactorPlanner.organizeImports(snapshot)
            extractVariableRefactor.id -> RefactorPlanner.extractVariable(
                snapshot = snapshot,
                expression = arguments.getValue("expression"),
                variableName = arguments.getValue("variableName"),
            )
            inlineVariableRefactor.id ->
                RefactorPlanner.inlineVariable(snapshot, arguments.getValue("variableName"))
            else -> null
        }
    }

    private fun document(
        documents: Map<DocumentId, DocumentSnapshot>,
        arguments: Map<String, String>,
    ): DocumentSnapshot? = documents[DocumentId(arguments.getValue("document"))]

    public fun byId(id: String): RefactorSpec? = allRefactorSpecs.firstOrNull { it.id == id }

    public fun multiFileRefactors(): List<RefactorSpec> = allRefactorSpecs.filter { it.multiFile }

    public fun summary(): String = allRefactorSpecs.joinToString("\n") { spec ->
        "${spec.id}: ${spec.title} (${spec.parameters.size} params, safety=${spec.safety}" +
            (if (spec.multiFile) ", multi-file" else "") + ")"
    }
}
