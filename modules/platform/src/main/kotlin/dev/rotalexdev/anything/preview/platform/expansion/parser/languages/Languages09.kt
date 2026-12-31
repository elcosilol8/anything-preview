package dev.rotalexdev.anything.preview.platform.expansion.parser.languages

import dev.rotalexdev.anything.preview.platform.Severity
import dev.rotalexdev.anything.preview.platform.expansion.parser.core.AssistanceSpec
import dev.rotalexdev.anything.preview.platform.expansion.parser.core.BlockCommentSpec
import dev.rotalexdev.anything.preview.platform.expansion.parser.core.BlockStyle
import dev.rotalexdev.anything.preview.platform.expansion.parser.core.DeclarationPattern
import dev.rotalexdev.anything.preview.platform.expansion.parser.core.LanguageDiagnosticRule
import dev.rotalexdev.anything.preview.platform.expansion.parser.core.LanguageIdentity
import dev.rotalexdev.anything.preview.platform.expansion.parser.core.LanguageSpec
import dev.rotalexdev.anything.preview.platform.expansion.parser.core.LexicalSpec
import dev.rotalexdev.anything.preview.platform.expansion.parser.core.SnippetSpec
import dev.rotalexdev.anything.preview.platform.expansion.parser.core.StringSpec
import dev.rotalexdev.anything.preview.platform.expansion.parser.core.StructureSpec
import dev.rotalexdev.anything.preview.platform.expansion.parser.core.SymbolKind
import dev.rotalexdev.anything.preview.platform.expansion.parser.grammar.Grammar
import dev.rotalexdev.anything.preview.platform.expansion.parser.grammar.grammar

/** Crystal language definition for the expansion parser catalog. */
public val crystalSpec: LanguageSpec = LanguageSpec(
    identity = LanguageIdentity(
        id = "crystal",
        displayName = "Crystal",
        extensions = listOf(
            "cr",
        ),
        fileNames = listOf(),
        mimeTypes = listOf(
            "text/x-crystal",
        ),
        aliases = listOf(
            "crystal",
        ),
    ),
    lexical = LexicalSpec(
        keywords = setOf(
            "abstract",
            "alias",
            "annotation",
            "as",
            "asm",
            "begin",
            "break",
            "case",
            "class",
            "def",
            "do",
            "else",
            "elsif",
            "end",
            "ensure",
            "enum",
            "extend",
            "false",
            "for",
            "fun",
            "if",
            "in",
            "include",
            "instance_sizeof",
            "is",
            "lib",
            "macro",
            "module",
            "next",
            "nil",
            "of",
            "out",
            "pointerof",
            "private",
            "protected",
            "require",
            "rescue",
            "return",
            "select",
            "self",
            "sizeof",
            "struct",
            "super",
            "then",
            "true",
            "type",
            "typeof",
            "undef",
            "union",
            "unless",
            "until",
            "verbatim",
            "when",
            "while",
            "with",
            "yield",
        ),
        typeNames = setOf(
            "Int32",
            "Int64",
            "Float64",
            "Bool",
            "Char",
            "String",
            "Array",
            "Hash",
            "Set",
            "Tuple",
            "NamedTuple",
            "Nil",
        ),
        builtins = setOf(
            "puts",
            "print",
            "p",
            "raise",
            "each",
            "map",
            "reject",
            "size",
            "empty",
        ),
        operators = listOf(
            "==",
            "!=",
            "<=",
            ">=",
            "<=>",
            "===",
            "..",
            "...",
            "=",
            "<",
            ">",
            "+",
            "-",
            "*",
            "/",
            "%",
            "!",
            "&",
            "|",
            "^",
            "~",
        ),
        lineComments = listOf(
            "#",
        ),
        blockComments = listOf(),
        strings = listOf(
            StringSpec(
                quote = "\"",
                multiline = false,
                escapes = true,
                prefixes = listOf(),
            ),
            StringSpec(
                quote = "'",
                multiline = false,
                escapes = true,
                prefixes = listOf(),
            ),
        ),
        caseSensitive = true,
    ),
    structure = StructureSpec(
        blockStyle = BlockStyle.END_KEYWORD,
        declarations = listOf(
            DeclarationPattern(
                kind = SymbolKind.CLASS,
                regex = "\\bclass\\s+([A-Za-z_][A-Za-z0-9_]*)",
                nameGroup = 1,
                description = "Crystal class declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.FUNCTION,
                regex = "\\bdef\\s+([A-Za-z_][A-Za-z0-9_]*)",
                nameGroup = 1,
                description = "Crystal function declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.VARIABLE,
                regex = "(@name)\\s*=",
                nameGroup = 1,
                description = "Crystal variable assignment",
            ),
            DeclarationPattern(
                kind = SymbolKind.CONSTANT,
                regex = "\\b([A-Z][A-Z0-9_]{2,})\\s*=",
                nameGroup = 1,
                description = "Crystal constant assignment",
            ),
            DeclarationPattern(
                kind = SymbolKind.MODULE,
                regex = "^\\s*(?:import|use|require|include|using)\\s+([A-Za-z_][A-Za-z0-9_.]*)",
                nameGroup = 1,
                description = "Crystal import",
            ),
        ),
        foldingPairs = listOf(
            "{" to "}",
            "(" to ")",
            "[" to "]",
        ),
        indentOpeners = listOf(
            "{",
            "(",
            "[",
        ),
        indentClosers = listOf(
            "}",
            ")",
            "]",
        ),
        statementTerminators = listOf(),
        annotationPrefix = null,
        preprocessorPrefix = null,
    ),
    assistance = AssistanceSpec(
        snippets = listOf(
            SnippetSpec(
                trigger = "fn",
                title = "Crystal function",
                body = listOf(
                    "def \u00241",
                    "  \u00240",
                    "end",
                ),
                description = "Define a Crystal function",
            ),
            SnippetSpec(
                trigger = "if",
                title = "Crystal conditional",
                body = listOf(
                    "if \u00241",
                    "  \u00242",
                    "else",
                    "  \u00240",
                    "end",
                ),
                description = "Crystal if/else",
            ),
            SnippetSpec(
                trigger = "for",
                title = "Crystal loop",
                body = listOf(
                    "for \u00241 in \u00242",
                    "  \u00240",
                    "end",
                ),
                description = "Crystal for loop",
            ),
            SnippetSpec(
                trigger = "class",
                title = "Crystal class",
                body = listOf(
                    "class \u00241",
                    "  \u00240",
                    "end",
                ),
                description = "Define a Crystal class",
            ),
        ),
        diagnosticRules = listOf(
            LanguageDiagnosticRule(
                id = "crystal-debug-output",
                regex = "\\bputs\\b",
                message = "Debug output via puts should not ship in Crystal",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "crystal-forbidden",
                regex = "pointerof",
                message = "'pointerof' is discouraged in Crystal",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "crystal-pointerof",
                regex = "\\bpointerof\\b",
                message = "Raw pointers bypass safety",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "crystal-type-name-case",
                regex = "\\bclass\\s+[a-z]",
                message = "Crystal type names should start with an uppercase letter",
                severity = Severity.HINT,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "crystal-todo-marker",
                regex = "\\bTODO\\b",
                message = "Unresolved TODO in Crystal source",
                severity = Severity.INFO,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "crystal-long-identifier",
                regex = "\\b[A-Za-z_][A-Za-z0-9_]{40,}\\b",
                message = "Identifier longer than 40 characters in Crystal",
                severity = Severity.HINT,
                negated = false,
            ),
        ),
        sampleLines = listOf(
            "class Greeter",
            "  def initialize(@name : String)",
            "  end",
            "  def greet",
            "    \"Hello #{@name}\"",
            "  end",
            "end",
        ),
        debugPrintToken = "puts",
        forbiddenTokens = listOf(
            "pointerof",
        ),
    ),
)

/** Grammar sketch for Crystal: declarations, statements and expressions. */
public fun crystalGrammar(): Grammar = grammar("crystal", "Program") {
    rule("Program") {
        alt("Declaration", "Program")
        epsilon()
    }
    rule("Declaration") {
        alt("'class'", "Identifier", "Block")
        alt("'def'", "Identifier", "Group", "Block")
        alt("Statement")
    }
    rule("Block") {
        alt("'{'", "Program", "'}'")
        alt("Statement")
    }
    rule("Group") {
        alt("'('", "ExpressionList", "')'")
        epsilon()
    }
    rule("Statement") {
        alt("'if'", "Expression", "Block")
        alt("'return'", "Expression")
        alt("Expression")
    }
    rule("ExpressionList") {
        alt("Expression", "ExpressionTail")
        epsilon()
    }
    rule("ExpressionTail") {
        alt("','", "Expression", "ExpressionTail")
        epsilon()
    }
    rule("Expression") {
        alt("Term", "OperatorTail")
    }
    rule("OperatorTail") {
        alt("Operator", "Term", "OperatorTail")
        epsilon()
    }
    rule("Term") {
        alt("Identifier")
        alt("Literal")
        alt("Group")
    }
    rule("Identifier") {
        alt("'identifier'")
    }
    rule("Literal") {
        alt("'string'")
        alt("'number'")
    }
    rule("Operator") {
        alt("'+'")
        alt("'-'")
        alt("'*'")
        alt("'/'")
    }
}

/** Bash language definition for the expansion parser catalog. */
public val bashSpec: LanguageSpec = LanguageSpec(
    identity = LanguageIdentity(
        id = "bash",
        displayName = "Bash",
        extensions = listOf(
            "sh",
            "bash",
            "zsh",
        ),
        fileNames = listOf(),
        mimeTypes = listOf(
            "text/x-bash",
        ),
        aliases = listOf(
            "bash",
        ),
    ),
    lexical = LexicalSpec(
        keywords = setOf(
            "if",
            "then",
            "else",
            "elif",
            "fi",
            "case",
            "esac",
            "for",
            "select",
            "while",
            "until",
            "do",
            "done",
            "function",
            "time",
            "coproc",
            "in",
            "echo",
            "printf",
            "read",
            "local",
            "export",
            "readonly",
            "declare",
            "typeset",
            "let",
            "shift",
            "set",
            "unset",
            "source",
            "alias",
            "unalias",
            "bg",
            "fg",
            "jobs",
            "kill",
            "wait",
            "trap",
            "exec",
            "eval",
            "exit",
            "return",
            "break",
            "continue",
            "test",
            "true",
            "false",
        ),
        typeNames = setOf(
            "string",
            "integer",
            "array",
            "associative",
        ),
        builtins = setOf(
            "cd",
            "pwd",
            "ls",
            "grep",
            "sed",
            "awk",
            "cut",
            "sort",
            "uniq",
            "head",
            "tail",
            "wc",
            "mkdir",
            "rm",
            "cp",
            "mv",
            "chmod",
        ),
        operators = listOf(
            "==",
            "!=",
            "<=",
            ">=",
            "&&",
            "||",
            "=",
            "<",
            ">",
            "+",
            "-",
            "*",
            "/",
            "%",
            "!",
            "&",
            "|",
        ),
        lineComments = listOf(
            "#",
        ),
        blockComments = listOf(),
        strings = listOf(
            StringSpec(
                quote = "\"",
                multiline = false,
                escapes = true,
                prefixes = listOf(),
            ),
            StringSpec(
                quote = "'",
                multiline = false,
                escapes = false,
                prefixes = listOf(),
            ),
        ),
        caseSensitive = true,
    ),
    structure = StructureSpec(
        blockStyle = BlockStyle.BRACES,
        declarations = listOf(
            DeclarationPattern(
                kind = SymbolKind.CLASS,
                regex = "\\bgreet\\s+([A-Za-z_][A-Za-z0-9_]*)",
                nameGroup = 1,
                description = "Bash class declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.FUNCTION,
                regex = "^([a-z_][A-Za-z0-9_]*)\\s*\\(\\)\\s*\\{",
                nameGroup = 1,
                description = "Bash function definition",
            ),
            DeclarationPattern(
                kind = SymbolKind.VARIABLE,
                regex = "\\blocal\\s+([A-Za-z_][A-Za-z0-9_]*)",
                nameGroup = 1,
                description = "Bash variable declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.CONSTANT,
                regex = "\\b([A-Z][A-Z0-9_]{2,})\\s*=",
                nameGroup = 1,
                description = "Bash constant assignment",
            ),
            DeclarationPattern(
                kind = SymbolKind.MODULE,
                regex = "^\\s*(?:import|use|require|include|using)\\s+([A-Za-z_][A-Za-z0-9_.]*)",
                nameGroup = 1,
                description = "Bash import",
            ),
        ),
        foldingPairs = listOf(
            "{" to "}",
            "(" to ")",
            "[" to "]",
        ),
        indentOpeners = listOf(
            "{",
            "(",
            "[",
        ),
        indentClosers = listOf(
            "}",
            ")",
            "]",
        ),
        statementTerminators = listOf(
            ";",
        ),
        annotationPrefix = null,
        preprocessorPrefix = null,
    ),
    assistance = AssistanceSpec(
        snippets = listOf(
            SnippetSpec(
                trigger = "fn",
                title = "Bash function",
                body = listOf(
                    "greet \u00241(\u00242) {",
                    "    \u00240",
                    "}",
                ),
                description = "Define a Bash function",
            ),
            SnippetSpec(
                trigger = "if",
                title = "Bash conditional",
                body = listOf(
                    "if (\u00241) {",
                    "    \u00242",
                    "} else {",
                    "    \u00240",
                    "}",
                ),
                description = "Bash if/else",
            ),
            SnippetSpec(
                trigger = "for",
                title = "Bash loop",
                body = listOf(
                    "for (\u00241) {",
                    "    \u00240",
                    "}",
                ),
                description = "Bash for loop",
            ),
            SnippetSpec(
                trigger = "class",
                title = "Bash class",
                body = listOf(
                    "greet \u00241 {",
                    "    \u00240",
                    "}",
                ),
                description = "Define a Bash class",
            ),
        ),
        diagnosticRules = listOf(
            LanguageDiagnosticRule(
                id = "bash-debug-output",
                regex = "\\becho\\b",
                message = "Debug output via echo should not ship in Bash",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "bash-forbidden",
                regex = "eval",
                message = "'eval' is discouraged in Bash",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "bash-eval",
                regex = "\\beval\\b",
                message = "eval on untrusted input is command injection",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "bash-type-name-case",
                regex = "\\bgreet\\s+[a-z]",
                message = "Bash type names should start with an uppercase letter",
                severity = Severity.HINT,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "bash-empty-block",
                regex = "\\{\\s*\\}",
                message = "Empty block in Bash; add a comment or remove it",
                severity = Severity.HINT,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "bash-long-identifier",
                regex = "\\b[A-Za-z_][A-Za-z0-9_]{40,}\\b",
                message = "Identifier longer than 40 characters in Bash",
                severity = Severity.HINT,
                negated = false,
            ),
        ),
        sampleLines = listOf(
            "#!/usr/bin/env bash",
            "greet() {",
            "  local message=\"Hello\"",
            "  printf '%s %s\\n' \"\u0024message\" \"\u00241\"",
            "}",
            "greet \"Ada\"",
        ),
        debugPrintToken = "echo",
        forbiddenTokens = listOf(
            "eval",
        ),
    ),
)

/** Grammar sketch for Bash: declarations, statements and expressions. */
public fun bashGrammar(): Grammar = grammar("bash", "Program") {
    rule("Program") {
        alt("Declaration", "Program")
        epsilon()
    }
    rule("Declaration") {
        alt("'greet'", "Identifier", "Block")
        alt("'greet'", "Identifier", "Group", "Block")
        alt("Statement")
    }
    rule("Block") {
        alt("'{'", "Program", "'}'")
        alt("Statement")
    }
    rule("Group") {
        alt("'('", "ExpressionList", "')'")
        epsilon()
    }
    rule("Statement") {
        alt("'if'", "Expression", "Block")
        alt("'return'", "Expression")
        alt("Expression")
    }
    rule("ExpressionList") {
        alt("Expression", "ExpressionTail")
        epsilon()
    }
    rule("ExpressionTail") {
        alt("','", "Expression", "ExpressionTail")
        epsilon()
    }
    rule("Expression") {
        alt("Term", "OperatorTail")
    }
    rule("OperatorTail") {
        alt("Operator", "Term", "OperatorTail")
        epsilon()
    }
    rule("Term") {
        alt("Identifier")
        alt("Literal")
        alt("Group")
    }
    rule("Identifier") {
        alt("'identifier'")
    }
    rule("Literal") {
        alt("'string'")
        alt("'number'")
    }
    rule("Operator") {
        alt("'+'")
        alt("'-'")
        alt("'*'")
        alt("'/'")
    }
}

/** PowerShell language definition for the expansion parser catalog. */
public val powershellSpec: LanguageSpec = LanguageSpec(
    identity = LanguageIdentity(
        id = "powershell",
        displayName = "PowerShell",
        extensions = listOf(
            "ps1",
            "psm1",
            "psd1",
        ),
        fileNames = listOf(),
        mimeTypes = listOf(
            "text/x-powershell",
        ),
        aliases = listOf(
            "powershell",
        ),
    ),
    lexical = LexicalSpec(
        keywords = setOf(
            "begin",
            "process",
            "end",
            "function",
            "filter",
            "workflow",
            "class",
            "enum",
            "if",
            "elseif",
            "else",
            "switch",
            "foreach",
            "for",
            "while",
            "do",
            "until",
            "break",
            "continue",
            "return",
            "try",
            "catch",
            "finally",
            "throw",
            "trap",
            "param",
            "dynamicparam",
            "data",
            "inlinescript",
            "parallel",
            "sequence",
            "configuration",
        ),
        typeNames = setOf(
            "string",
            "int",
            "long",
            "double",
            "bool",
            "array",
            "hashtable",
            "object",
            "datetime",
            "guid",
        ),
        builtins = setOf(
            "Write-Host",
            "Write-Output",
            "Get-ChildItem",
            "Set-Location",
            "Select-Object",
            "Where-Object",
            "ForEach-Object",
            "Test-Path",
        ),
        operators = listOf(
            "-eq",
            "-ne",
            "-lt",
            "-gt",
            "-le",
            "-ge",
            "-and",
            "-or",
            "-not",
            "=",
            "<",
            ">",
            "+",
            "-",
            "*",
            "/",
            "%",
            "!",
        ),
        lineComments = listOf(
            "#",
        ),
        blockComments = listOf(
            BlockCommentSpec(
                start = "<#",
                end = "#>",
                nested = false,
            ),
        ),
        strings = listOf(
            StringSpec(
                quote = "\"",
                multiline = false,
                escapes = true,
                prefixes = listOf(),
            ),
            StringSpec(
                quote = "'",
                multiline = false,
                escapes = false,
                prefixes = listOf(),
            ),
        ),
        caseSensitive = true,
    ),
    structure = StructureSpec(
        blockStyle = BlockStyle.BRACES,
        declarations = listOf(
            DeclarationPattern(
                kind = SymbolKind.CLASS,
                regex = "\\bfunction\\s+([A-Za-z_][A-Za-z0-9_]*)",
                nameGroup = 1,
                description = "PowerShell class declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.FUNCTION,
                regex = "\\bfunction\\s+([A-Za-z_][A-Za-z0-9_]*)",
                nameGroup = 1,
                description = "PowerShell function declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.VARIABLE,
                regex = "(\\\u0024message)\\s*=",
                nameGroup = 1,
                description = "PowerShell variable assignment",
            ),
            DeclarationPattern(
                kind = SymbolKind.CONSTANT,
                regex = "\\b([A-Z][A-Z0-9_]{2,})\\s*=",
                nameGroup = 1,
                description = "PowerShell constant assignment",
            ),
            DeclarationPattern(
                kind = SymbolKind.MODULE,
                regex = "^\\s*(?:import|use|require|include|using)\\s+([A-Za-z_][A-Za-z0-9_.]*)",
                nameGroup = 1,
                description = "PowerShell import",
            ),
        ),
        foldingPairs = listOf(
            "{" to "}",
            "(" to ")",
            "[" to "]",
        ),
        indentOpeners = listOf(
            "{",
            "(",
            "[",
        ),
        indentClosers = listOf(
            "}",
            ")",
            "]",
        ),
        statementTerminators = listOf(
            ";",
        ),
        annotationPrefix = null,
        preprocessorPrefix = null,
    ),
    assistance = AssistanceSpec(
        snippets = listOf(
            SnippetSpec(
                trigger = "fn",
                title = "PowerShell function",
                body = listOf(
                    "function \u00241(\u00242) {",
                    "    \u00240",
                    "}",
                ),
                description = "Define a PowerShell function",
            ),
            SnippetSpec(
                trigger = "if",
                title = "PowerShell conditional",
                body = listOf(
                    "if (\u00241) {",
                    "    \u00242",
                    "} else {",
                    "    \u00240",
                    "}",
                ),
                description = "PowerShell if/else",
            ),
            SnippetSpec(
                trigger = "for",
                title = "PowerShell loop",
                body = listOf(
                    "for (\u00241) {",
                    "    \u00240",
                    "}",
                ),
                description = "PowerShell for loop",
            ),
            SnippetSpec(
                trigger = "class",
                title = "PowerShell class",
                body = listOf(
                    "function \u00241 {",
                    "    \u00240",
                    "}",
                ),
                description = "Define a PowerShell class",
            ),
        ),
        diagnosticRules = listOf(
            LanguageDiagnosticRule(
                id = "powershell-debug-output",
                regex = "\\bWrite\\-Host\\b",
                message = "Debug output via Write-Host should not ship in PowerShell",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "powershell-forbidden",
                regex = "Invoke\\-Expression",
                message = "'Invoke-Expression' is discouraged in PowerShell",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "ps-invoke-expression",
                regex = "Invoke-Expression",
                message = "Invoke-Expression is command injection risk",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "powershell-type-name-case",
                regex = "\\bfunction\\s+[a-z]",
                message = "PowerShell type names should start with an uppercase letter",
                severity = Severity.HINT,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "powershell-empty-block",
                regex = "\\{\\s*\\}",
                message = "Empty block in PowerShell; add a comment or remove it",
                severity = Severity.HINT,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "powershell-long-identifier",
                regex = "\\b[A-Za-z_][A-Za-z0-9_]{40,}\\b",
                message = "Identifier longer than 40 characters in PowerShell",
                severity = Severity.HINT,
                negated = false,
            ),
        ),
        sampleLines = listOf(
            "function Get-Greeting {",
            "    param([string]\u0024Name)",
            "    \u0024message = \"Hello\"",
            "    return \"\u0024message \u0024Name\"",
            "}",
        ),
        debugPrintToken = "Write-Host",
        forbiddenTokens = listOf(),
    ),
)

/** Grammar sketch for PowerShell: declarations, statements and expressions. */
public fun powershellGrammar(): Grammar = grammar("powershell", "Program") {
    rule("Program") {
        alt("Declaration", "Program")
        epsilon()
    }
    rule("Declaration") {
        alt("'function'", "Identifier", "Block")
        alt("'function'", "Identifier", "Group", "Block")
        alt("Statement")
    }
    rule("Block") {
        alt("'{'", "Program", "'}'")
        alt("Statement")
    }
    rule("Group") {
        alt("'('", "ExpressionList", "')'")
        epsilon()
    }
    rule("Statement") {
        alt("'if'", "Expression", "Block")
        alt("'return'", "Expression")
        alt("Expression")
    }
    rule("ExpressionList") {
        alt("Expression", "ExpressionTail")
        epsilon()
    }
    rule("ExpressionTail") {
        alt("','", "Expression", "ExpressionTail")
        epsilon()
    }
    rule("Expression") {
        alt("Term", "OperatorTail")
    }
    rule("OperatorTail") {
        alt("Operator", "Term", "OperatorTail")
        epsilon()
    }
    rule("Term") {
        alt("Identifier")
        alt("Literal")
        alt("Group")
    }
    rule("Identifier") {
        alt("'identifier'")
    }
    rule("Literal") {
        alt("'string'")
        alt("'number'")
    }
    rule("Operator") {
        alt("'+'")
        alt("'-'")
        alt("'*'")
        alt("'/'")
    }
}

/** Solidity language definition for the expansion parser catalog. */
public val soliditySpec: LanguageSpec = LanguageSpec(
    identity = LanguageIdentity(
        id = "solidity",
        displayName = "Solidity",
        extensions = listOf(
            "sol",
        ),
        fileNames = listOf(),
        mimeTypes = listOf(
            "text/x-solidity",
        ),
        aliases = listOf(
            "solidity",
        ),
    ),
    lexical = LexicalSpec(
        keywords = setOf(
            "abstract",
            "anonymous",
            "as",
            "assembly",
            "assert",
            "break",
            "catch",
            "constant",
            "constructor",
            "continue",
            "contract",
            "delete",
            "do",
            "else",
            "emit",
            "enum",
            "error",
            "event",
            "external",
            "fallback",
            "false",
            "for",
            "function",
            "hex",
            "if",
            "immutable",
            "import",
            "indexed",
            "interface",
            "internal",
            "is",
            "library",
            "mapping",
            "memory",
            "modifier",
            "new",
            "override",
            "payable",
            "pragma",
            "private",
            "public",
            "pure",
            "receive",
            "require",
            "return",
            "returns",
            "revert",
            "storage",
            "struct",
            "true",
            "try",
            "type",
            "unchecked",
            "unicode",
            "using",
            "view",
            "virtual",
            "while",
        ),
        typeNames = setOf(
            "address",
            "bool",
            "string",
            "bytes",
            "uint",
            "uint256",
            "int",
            "int256",
            "byte",
            "bytes32",
        ),
        builtins = setOf(
            "keccak256",
            "sha256",
            "ecrecover",
            "blockhash",
            "gasleft",
            "msg",
            "block",
            "tx",
            "abi",
        ),
        operators = listOf(
            "==",
            "!=",
            "<=",
            ">=",
            "&&",
            "||",
            "++",
            "--",
            "+=",
            "-=",
            "*=",
            "/=",
            "%=",
            "->",
            "=>",
            "::",
            "?.",
            "?:",
            "..",
            "...",
            "=",
            "<",
            ">",
            "+",
            "-",
            "*",
            "/",
            "%",
            "!",
            "&",
            "|",
            "^",
            "~",
            "?",
            ":",
            "**",
        ),
        lineComments = listOf(
            "//",
        ),
        blockComments = listOf(
            BlockCommentSpec(
                start = "/*",
                end = "*/",
                nested = false,
            ),
        ),
        strings = listOf(
            StringSpec(
                quote = "\"",
                multiline = false,
                escapes = true,
                prefixes = listOf(),
            ),
            StringSpec(
                quote = "'",
                multiline = false,
                escapes = true,
                prefixes = listOf(),
            ),
        ),
        caseSensitive = true,
    ),
    structure = StructureSpec(
        blockStyle = BlockStyle.BRACES,
        declarations = listOf(
            DeclarationPattern(
                kind = SymbolKind.CLASS,
                regex = "\\bcontract\\s+([A-Za-z_][A-Za-z0-9_]*)",
                nameGroup = 1,
                description = "Solidity contract declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.FUNCTION,
                regex = "\\bfunction\\s+([A-Za-z_][A-Za-z0-9_]*)",
                nameGroup = 1,
                description = "Solidity function declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.VARIABLE,
                regex = "\\bstring\\s+([a-z_][A-Za-z0-9_]*)\\s*[=;:]",
                nameGroup = 1,
                description = "Solidity variable declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.CONSTANT,
                regex = "\\b([A-Z][A-Z0-9_]{2,})\\s*=",
                nameGroup = 1,
                description = "Solidity constant assignment",
            ),
            DeclarationPattern(
                kind = SymbolKind.MODULE,
                regex = "^\\s*(?:import|use|require|include|using)\\s+([A-Za-z_][A-Za-z0-9_.]*)",
                nameGroup = 1,
                description = "Solidity import",
            ),
        ),
        foldingPairs = listOf(
            "{" to "}",
            "(" to ")",
            "[" to "]",
        ),
        indentOpeners = listOf(
            "{",
            "(",
            "[",
        ),
        indentClosers = listOf(
            "}",
            ")",
            "]",
        ),
        statementTerminators = listOf(
            ";",
        ),
        annotationPrefix = null,
        preprocessorPrefix = null,
    ),
    assistance = AssistanceSpec(
        snippets = listOf(
            SnippetSpec(
                trigger = "fn",
                title = "Solidity function",
                body = listOf(
                    "function \u00241(\u00242) {",
                    "    \u00240",
                    "}",
                ),
                description = "Define a Solidity function",
            ),
            SnippetSpec(
                trigger = "if",
                title = "Solidity conditional",
                body = listOf(
                    "if (\u00241) {",
                    "    \u00242",
                    "} else {",
                    "    \u00240",
                    "}",
                ),
                description = "Solidity if/else",
            ),
            SnippetSpec(
                trigger = "for",
                title = "Solidity loop",
                body = listOf(
                    "for (\u00241) {",
                    "    \u00240",
                    "}",
                ),
                description = "Solidity for loop",
            ),
            SnippetSpec(
                trigger = "class",
                title = "Solidity class",
                body = listOf(
                    "contract \u00241 {",
                    "    \u00240",
                    "}",
                ),
                description = "Define a Solidity class",
            ),
        ),
        diagnosticRules = listOf(
            LanguageDiagnosticRule(
                id = "solidity-debug-output",
                regex = "\\bconsole\\b",
                message = "Debug output via console should not ship in Solidity",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "solidity-forbidden",
                regex = "tx\\.origin",
                message = "'tx.origin' is discouraged in Solidity",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "solidity-tx-origin",
                regex = "tx\\.origin",
                message = "tx.origin authentication is phishable",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "solidity-type-name-case",
                regex = "\\bcontract\\s+[a-z]",
                message = "Solidity type names should start with an uppercase letter",
                severity = Severity.HINT,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "solidity-empty-block",
                regex = "\\{\\s*\\}",
                message = "Empty block in Solidity; add a comment or remove it",
                severity = Severity.HINT,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "solidity-long-identifier",
                regex = "\\b[A-Za-z_][A-Za-z0-9_]{40,}\\b",
                message = "Identifier longer than 40 characters in Solidity",
                severity = Severity.HINT,
                negated = false,
            ),
        ),
        sampleLines = listOf(
            "// SPDX-License-Identifier: MIT",
            "pragma solidity ^0.8.20;",
            "contract Greeter {",
            "    function greet() public pure returns (string memory) {",
            "        return \"Hello\";",
            "    }",
            "}",
        ),
        debugPrintToken = "console",
        forbiddenTokens = listOf(),
    ),
)

/** Grammar sketch for Solidity: declarations, statements and expressions. */
public fun solidityGrammar(): Grammar = grammar("solidity", "Program") {
    rule("Program") {
        alt("Declaration", "Program")
        epsilon()
    }
    rule("Declaration") {
        alt("'contract'", "Identifier", "Block")
        alt("'function'", "Identifier", "Group", "Block")
        alt("Statement")
    }
    rule("Block") {
        alt("'{'", "Program", "'}'")
        alt("Statement")
    }
    rule("Group") {
        alt("'('", "ExpressionList", "')'")
        epsilon()
    }
    rule("Statement") {
        alt("'if'", "Expression", "Block")
        alt("'return'", "Expression")
        alt("Expression")
    }
    rule("ExpressionList") {
        alt("Expression", "ExpressionTail")
        epsilon()
    }
    rule("ExpressionTail") {
        alt("','", "Expression", "ExpressionTail")
        epsilon()
    }
    rule("Expression") {
        alt("Term", "OperatorTail")
    }
    rule("OperatorTail") {
        alt("Operator", "Term", "OperatorTail")
        epsilon()
    }
    rule("Term") {
        alt("Identifier")
        alt("Literal")
        alt("Group")
    }
    rule("Identifier") {
        alt("'identifier'")
    }
    rule("Literal") {
        alt("'string'")
        alt("'number'")
    }
    rule("Operator") {
        alt("'+'")
        alt("'-'")
        alt("'*'")
        alt("'/'")
    }
}
