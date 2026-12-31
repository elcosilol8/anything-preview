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

/** Julia language definition for the expansion parser catalog. */
public val juliaSpec: LanguageSpec = LanguageSpec(
    identity = LanguageIdentity(
        id = "julia",
        displayName = "Julia",
        extensions = listOf(
            "jl",
        ),
        fileNames = listOf(),
        mimeTypes = listOf(
            "text/x-julia",
        ),
        aliases = listOf(
            "julia",
        ),
    ),
    lexical = LexicalSpec(
        keywords = setOf(
            "abstract",
            "baremodule",
            "begin",
            "break",
            "catch",
            "const",
            "continue",
            "do",
            "else",
            "elseif",
            "end",
            "export",
            "false",
            "finally",
            "for",
            "function",
            "global",
            "if",
            "import",
            "let",
            "local",
            "macro",
            "module",
            "mutable",
            "new",
            "primitive",
            "quote",
            "return",
            "struct",
            "true",
            "try",
            "type",
            "using",
            "where",
            "while",
            "in",
            "isa",
        ),
        typeNames = setOf(
            "Int",
            "Int64",
            "Float64",
            "Bool",
            "String",
            "Char",
            "Vector",
            "Matrix",
            "Dict",
            "Set",
            "Tuple",
            "Array",
            "Any",
            "Nothing",
            "Missing",
        ),
        builtins = setOf(
            "println",
            "print",
            "length",
            "push",
            "append",
            "map",
            "filter",
            "reduce",
            "sort",
            "typeof",
            "string",
            "parse",
        ),
        operators = listOf(
            "==",
            "!=",
            "<=",
            ">=",
            "===",
            "!==",
            ".==",
            ".!=",
            "=",
            "<",
            ">",
            "+",
            "-",
            "*",
            "/",
            "%",
            "^",
            "&",
            "|",
            "~",
            "!",
            "::",
            "<:",
        ),
        lineComments = listOf(
            "#",
        ),
        blockComments = listOf(
            BlockCommentSpec(
                start = "#=",
                end = "=#",
                nested = true,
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
        blockStyle = BlockStyle.END_KEYWORD,
        declarations = listOf(
            DeclarationPattern(
                kind = SymbolKind.CLASS,
                regex = "\\bstruct\\s+([A-Za-z_][A-Za-z0-9_]*)",
                nameGroup = 1,
                description = "Julia struct declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.FUNCTION,
                regex = "\\bfunction\\s+([A-Za-z_][A-Za-z0-9_]*)",
                nameGroup = 1,
                description = "Julia function declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.VARIABLE,
                regex = "\\bname\\s+([A-Za-z_][A-Za-z0-9_]*)",
                nameGroup = 1,
                description = "Julia variable declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.CONSTANT,
                regex = "\\b([A-Z][A-Z0-9_]{2,})\\s*=",
                nameGroup = 1,
                description = "Julia constant assignment",
            ),
            DeclarationPattern(
                kind = SymbolKind.MODULE,
                regex = "^\\s*(?:import|use|require|include|using)\\s+([A-Za-z_][A-Za-z0-9_.]*)",
                nameGroup = 1,
                description = "Julia import",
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
                title = "Julia function",
                body = listOf(
                    "function \u00241",
                    "  \u00240",
                    "end",
                ),
                description = "Define a Julia function",
            ),
            SnippetSpec(
                trigger = "if",
                title = "Julia conditional",
                body = listOf(
                    "if \u00241",
                    "  \u00242",
                    "else",
                    "  \u00240",
                    "end",
                ),
                description = "Julia if/else",
            ),
            SnippetSpec(
                trigger = "for",
                title = "Julia loop",
                body = listOf(
                    "for \u00241 in \u00242",
                    "  \u00240",
                    "end",
                ),
                description = "Julia for loop",
            ),
            SnippetSpec(
                trigger = "class",
                title = "Julia class",
                body = listOf(
                    "struct \u00241",
                    "  \u00240",
                    "end",
                ),
                description = "Define a Julia class",
            ),
        ),
        diagnosticRules = listOf(
            LanguageDiagnosticRule(
                id = "julia-debug-output",
                regex = "\\bprintln\\b",
                message = "Debug output via println should not ship in Julia",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "julia-forbidden",
                regex = "eval",
                message = "'eval' is discouraged in Julia",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "julia-type-instability",
                regex = "::Any\\b",
                message = "Any fields hurt type stability",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "julia-type-name-case",
                regex = "\\bstruct\\s+[a-z]",
                message = "Julia type names should start with an uppercase letter",
                severity = Severity.HINT,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "julia-todo-marker",
                regex = "\\bTODO\\b",
                message = "Unresolved TODO in Julia source",
                severity = Severity.INFO,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "julia-long-identifier",
                regex = "\\b[A-Za-z_][A-Za-z0-9_]{40,}\\b",
                message = "Identifier longer than 40 characters in Julia",
                severity = Severity.HINT,
                negated = false,
            ),
        ),
        sampleLines = listOf(
            "struct Greeter",
            "    name::String",
            "end",
            "function greet(g::Greeter)",
            "    return \"Hello \" * g.name",
            "end",
        ),
        debugPrintToken = "println",
        forbiddenTokens = listOf(
            "eval",
        ),
    ),
)

/** Grammar sketch for Julia: declarations, statements and expressions. */
public fun juliaGrammar(): Grammar = grammar("julia", "Program") {
    rule("Program") {
        alt("Declaration", "Program")
        epsilon()
    }
    rule("Declaration") {
        alt("'struct'", "Identifier", "Block")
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

/** Haskell language definition for the expansion parser catalog. */
public val haskellSpec: LanguageSpec = LanguageSpec(
    identity = LanguageIdentity(
        id = "haskell",
        displayName = "Haskell",
        extensions = listOf(
            "hs",
            "lhs",
        ),
        fileNames = listOf(),
        mimeTypes = listOf(
            "text/x-haskell",
        ),
        aliases = listOf(
            "haskell",
        ),
    ),
    lexical = LexicalSpec(
        keywords = setOf(
            "as",
            "case",
            "class",
            "data",
            "default",
            "deriving",
            "do",
            "else",
            "foreign",
            "hiding",
            "if",
            "import",
            "in",
            "infix",
            "infixl",
            "infixr",
            "instance",
            "let",
            "module",
            "newtype",
            "of",
            "qualified",
            "then",
            "type",
            "where",
            "forall",
            "family",
            "role",
            "pattern",
            "proc",
            "rec",
            "mdo",
        ),
        typeNames = setOf(
            "Int",
            "Integer",
            "Double",
            "Float",
            "Bool",
            "Char",
            "String",
            "Maybe",
            "Either",
            "IO",
            "List",
            "Monad",
            "Functor",
            "Applicative",
        ),
        builtins = setOf(
            "putStrLn",
            "print",
            "show",
            "read",
            "map",
            "filter",
            "foldr",
            "foldl",
            "length",
            "head",
            "tail",
            "reverse",
            "zip",
        ),
        operators = listOf(
            "==",
            "/=",
            "<=",
            ">=",
            "&&",
            "||",
            "++",
            "::",
            "->",
            "=>",
            "<-",
            ">>=",
            "=<<",
            "<\u0024>",
            "<*>",
            "=",
            "<",
            ">",
            "+",
            "-",
            "*",
            "/",
            "%",
            "\u0024",
            ".",
        ),
        lineComments = listOf(
            "--",
        ),
        blockComments = listOf(
            BlockCommentSpec(
                start = "{-",
                end = "-}",
                nested = true,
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
        blockStyle = BlockStyle.INDENTATION,
        declarations = listOf(
            DeclarationPattern(
                kind = SymbolKind.CLASS,
                regex = "\\bdata\\s+([A-Za-z_][A-Za-z0-9_]*)",
                nameGroup = 1,
                description = "Haskell data declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.FUNCTION,
                regex = "^([a-z_][A-Za-z0-9_]*)\\s*\\(\\)\\s*\\{",
                nameGroup = 1,
                description = "Haskell function definition",
            ),
            DeclarationPattern(
                kind = SymbolKind.VARIABLE,
                regex = "\\bname\\s+([A-Za-z_][A-Za-z0-9_]*)",
                nameGroup = 1,
                description = "Haskell variable declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.CONSTANT,
                regex = "\\b([A-Z][A-Z0-9_]{2,})\\s*=",
                nameGroup = 1,
                description = "Haskell constant assignment",
            ),
            DeclarationPattern(
                kind = SymbolKind.MODULE,
                regex = "^\\s*(?:import|use|require|include|using)\\s+([A-Za-z_][A-Za-z0-9_.]*)",
                nameGroup = 1,
                description = "Haskell import",
            ),
        ),
        foldingPairs = listOf(
            "(" to ")",
            "[" to "]",
        ),
        indentOpeners = listOf(
            "(",
            "[",
        ),
        indentClosers = listOf(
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
                title = "Haskell function",
                body = listOf(
                    "greet \u00241(\u00242):",
                    "    \u00240",
                ),
                description = "Define a Haskell function",
            ),
            SnippetSpec(
                trigger = "if",
                title = "Haskell conditional",
                body = listOf(
                    "if \u00241:",
                    "    \u00242",
                    "else:",
                    "    \u00240",
                ),
                description = "Haskell if/else",
            ),
            SnippetSpec(
                trigger = "for",
                title = "Haskell loop",
                body = listOf(
                    "for \u00241 in \u00242:",
                    "    \u00240",
                ),
                description = "Haskell for loop",
            ),
            SnippetSpec(
                trigger = "class",
                title = "Haskell class",
                body = listOf(
                    "data \u00241:",
                    "    \u00240",
                ),
                description = "Define a Haskell class",
            ),
        ),
        diagnosticRules = listOf(
            LanguageDiagnosticRule(
                id = "haskell-debug-output",
                regex = "\\bputStrLn\\b",
                message = "Debug output via putStrLn should not ship in Haskell",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "haskell-forbidden",
                regex = "undefined",
                message = "'undefined' is discouraged in Haskell",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "haskell-partial-head",
                regex = "\\bhead\\s+",
                message = "head is partial; pattern match instead",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "haskell-type-name-case",
                regex = "\\bdata\\s+[a-z]",
                message = "Haskell type names should start with an uppercase letter",
                severity = Severity.HINT,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "haskell-pass-only",
                regex = "^\\s*pass\\s*\u0024",
                message = "pass-only body in Haskell is probably unfinished",
                severity = Severity.HINT,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "haskell-long-identifier",
                regex = "\\b[A-Za-z_][A-Za-z0-9_]{40,}\\b",
                message = "Identifier longer than 40 characters in Haskell",
                severity = Severity.HINT,
                negated = false,
            ),
        ),
        sampleLines = listOf(
            "module Greeter where",
            "data Greeter = Greeter String",
            "greet :: Greeter -> String",
            "greet (Greeter name) = \"Hello \" ++ name",
        ),
        debugPrintToken = "putStrLn",
        forbiddenTokens = listOf(
            "undefined",
        ),
    ),
)

/** Grammar sketch for Haskell: declarations, statements and expressions. */
public fun haskellGrammar(): Grammar = grammar("haskell", "Program") {
    rule("Program") {
        alt("Declaration", "Program")
        epsilon()
    }
    rule("Declaration") {
        alt("'data'", "Identifier", "Block")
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

/** Erlang language definition for the expansion parser catalog. */
public val erlangSpec: LanguageSpec = LanguageSpec(
    identity = LanguageIdentity(
        id = "erlang",
        displayName = "Erlang",
        extensions = listOf(
            "erl",
            "hrl",
        ),
        fileNames = listOf(),
        mimeTypes = listOf(
            "text/x-erlang",
        ),
        aliases = listOf(
            "erlang",
        ),
    ),
    lexical = LexicalSpec(
        keywords = setOf(
            "after",
            "begin",
            "case",
            "catch",
            "cond",
            "end",
            "fun",
            "if",
            "let",
            "of",
            "query",
            "receive",
            "try",
            "when",
            "and",
            "andalso",
            "band",
            "bnot",
            "bor",
            "bsl",
            "bsr",
            "bxor",
            "div",
            "not",
            "or",
            "orelse",
            "rem",
            "xor",
            "maybe",
            "else",
        ),
        typeNames = setOf(
            "atom",
            "binary",
            "bitstring",
            "boolean",
            "byte",
            "char",
            "float",
            "integer",
            "list",
            "map",
            "number",
            "pid",
            "port",
            "reference",
            "tuple",
        ),
        builtins = setOf(
            "io",
            "format",
            "lists",
            "filter",
            "foldl",
            "length",
            "hd",
            "tl",
            "atom_to_list",
            "integer_to_list",
            "spawn",
            "send",
        ),
        operators = listOf(
            "==",
            "/=",
            "=:=",
            "=/=",
            "=<",
            ">=",
            "++",
            "--",
            "->",
            "<-",
            "=",
            "<",
            ">",
            "+",
            "-",
            "*",
            "/",
            "!",
            "?",
            "#",
        ),
        lineComments = listOf(
            "%",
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
                kind = SymbolKind.MODULE,
                regex = "^-module\\((\\w+)\\)",
                nameGroup = 1,
                description = "Erlang module",
            ),
            DeclarationPattern(
                kind = SymbolKind.FUNCTION,
                regex = "^([a-z_]\\w*)\\([^)]*\\)\\s*->",
                nameGroup = 1,
                description = "Erlang function",
            ),
            DeclarationPattern(
                kind = SymbolKind.VARIABLE,
                regex = "\\b([A-Z][A-Za-z0-9_]*)\\s*=",
                nameGroup = 1,
                description = "Erlang variable",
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
                title = "Erlang function",
                body = listOf(
                    "greet \u00241",
                    "  \u00240",
                    "end",
                ),
                description = "Define a Erlang function",
            ),
            SnippetSpec(
                trigger = "if",
                title = "Erlang conditional",
                body = listOf(
                    "if \u00241",
                    "  \u00242",
                    "else",
                    "  \u00240",
                    "end",
                ),
                description = "Erlang if/else",
            ),
            SnippetSpec(
                trigger = "for",
                title = "Erlang loop",
                body = listOf(
                    "for \u00241 in \u00242",
                    "  \u00240",
                    "end",
                ),
                description = "Erlang for loop",
            ),
            SnippetSpec(
                trigger = "class",
                title = "Erlang class",
                body = listOf(
                    "-module \u00241",
                    "  \u00240",
                    "end",
                ),
                description = "Define a Erlang class",
            ),
        ),
        diagnosticRules = listOf(
            LanguageDiagnosticRule(
                id = "erlang-debug-output",
                regex = "\\bformat\\b",
                message = "Debug output via format should not ship in Erlang",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "erlang-forbidden",
                regex = "apply",
                message = "'apply' is discouraged in Erlang",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "erlang-apply",
                regex = "\\bapply\\s*\\(",
                message = "apply hides the call target from tooling",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "erlang-todo-marker",
                regex = "\\bTODO\\b",
                message = "Unresolved TODO in Erlang source",
                severity = Severity.INFO,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "erlang-long-identifier",
                regex = "\\b[A-Za-z_][A-Za-z0-9_]{40,}\\b",
                message = "Identifier longer than 40 characters in Erlang",
                severity = Severity.HINT,
                negated = false,
            ),
        ),
        sampleLines = listOf(
            "-module(greeter).",
            "-export([greet/1]).",
            "greet(Name) ->",
            "    \"Hello \" ++ Name.",
        ),
        debugPrintToken = "format",
        forbiddenTokens = listOf(
            "apply",
        ),
    ),
)

/** Grammar sketch for Erlang: declarations, statements and expressions. */
public fun erlangGrammar(): Grammar = grammar("erlang", "Program") {
    rule("Program") {
        alt("Declaration", "Program")
        epsilon()
    }
    rule("Declaration") {
        alt("'-module'", "Identifier", "Block")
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

/** Elixir language definition for the expansion parser catalog. */
public val elixirSpec: LanguageSpec = LanguageSpec(
    identity = LanguageIdentity(
        id = "elixir",
        displayName = "Elixir",
        extensions = listOf(
            "ex",
            "exs",
        ),
        fileNames = listOf(),
        mimeTypes = listOf(
            "text/x-elixir",
        ),
        aliases = listOf(
            "elixir",
        ),
    ),
    lexical = LexicalSpec(
        keywords = setOf(
            "defmodule",
            "def",
            "defp",
            "defmacro",
            "defmacrop",
            "defmodule",
            "defprotocol",
            "defimpl",
            "defrecord",
            "defexception",
            "alias",
            "import",
            "require",
            "use",
            "if",
            "unless",
            "cond",
            "case",
            "when",
            "and",
            "or",
            "not",
            "in",
            "fn",
            "do",
            "end",
            "true",
            "false",
            "nil",
            "rescue",
            "catch",
            "after",
            "receive",
            "try",
            "with",
            "for",
            "quote",
            "unquote",
            "super",
        ),
        typeNames = setOf(
            "atom",
            "binary",
            "bitstring",
            "boolean",
            "float",
            "function",
            "integer",
            "list",
            "map",
            "number",
            "pid",
            "port",
            "reference",
            "tuple",
        ),
        builtins = setOf(
            "IO",
            "puts",
            "inspect",
            "Enum",
            "filter",
            "reduce",
            "length",
            "hd",
            "tl",
            "to_string",
            "String",
            "trim",
            "split",
        ),
        operators = listOf(
            "==",
            "!=",
            "===",
            "!==",
            "<=",
            ">=",
            "<>",
            "|>",
            "..",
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
                regex = "\\bdefmodule\\s+([A-Za-z_][A-Za-z0-9_]*)",
                nameGroup = 1,
                description = "Elixir defmodule declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.FUNCTION,
                regex = "\\bdef\\s+([A-Za-z_][A-Za-z0-9_]*)",
                nameGroup = 1,
                description = "Elixir function declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.VARIABLE,
                regex = "\\bmessage\\s+([A-Za-z_][A-Za-z0-9_]*)",
                nameGroup = 1,
                description = "Elixir variable declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.CONSTANT,
                regex = "\\b([A-Z][A-Z0-9_]{2,})\\s*=",
                nameGroup = 1,
                description = "Elixir constant assignment",
            ),
            DeclarationPattern(
                kind = SymbolKind.MODULE,
                regex = "^\\s*(?:import|use|require|include|using)\\s+([A-Za-z_][A-Za-z0-9_.]*)",
                nameGroup = 1,
                description = "Elixir import",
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
                title = "Elixir function",
                body = listOf(
                    "def \u00241",
                    "  \u00240",
                    "end",
                ),
                description = "Define a Elixir function",
            ),
            SnippetSpec(
                trigger = "if",
                title = "Elixir conditional",
                body = listOf(
                    "if \u00241",
                    "  \u00242",
                    "else",
                    "  \u00240",
                    "end",
                ),
                description = "Elixir if/else",
            ),
            SnippetSpec(
                trigger = "for",
                title = "Elixir loop",
                body = listOf(
                    "for \u00241 in \u00242",
                    "  \u00240",
                    "end",
                ),
                description = "Elixir for loop",
            ),
            SnippetSpec(
                trigger = "class",
                title = "Elixir class",
                body = listOf(
                    "defmodule \u00241",
                    "  \u00240",
                    "end",
                ),
                description = "Define a Elixir class",
            ),
        ),
        diagnosticRules = listOf(
            LanguageDiagnosticRule(
                id = "elixir-debug-output",
                regex = "\\bputs\\b",
                message = "Debug output via puts should not ship in Elixir",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "elixir-forbidden",
                regex = "Code\\.eval_string",
                message = "'Code.eval_string' is discouraged in Elixir",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "elixir-eval",
                regex = "eval_string",
                message = "Evaluating strings is a security risk",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "elixir-type-name-case",
                regex = "\\bdefmodule\\s+[a-z]",
                message = "Elixir type names should start with an uppercase letter",
                severity = Severity.HINT,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "elixir-todo-marker",
                regex = "\\bTODO\\b",
                message = "Unresolved TODO in Elixir source",
                severity = Severity.INFO,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "elixir-long-identifier",
                regex = "\\b[A-Za-z_][A-Za-z0-9_]{40,}\\b",
                message = "Identifier longer than 40 characters in Elixir",
                severity = Severity.HINT,
                negated = false,
            ),
        ),
        sampleLines = listOf(
            "defmodule Greeter do",
            "  def greet(name) do",
            "    message = \"Hello\"",
            "    message <> name",
            "  end",
            "end",
        ),
        debugPrintToken = "puts",
        forbiddenTokens = listOf(),
    ),
)

/** Grammar sketch for Elixir: declarations, statements and expressions. */
public fun elixirGrammar(): Grammar = grammar("elixir", "Program") {
    rule("Program") {
        alt("Declaration", "Program")
        epsilon()
    }
    rule("Declaration") {
        alt("'defmodule'", "Identifier", "Block")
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
