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

/** OCaml language definition for the expansion parser catalog. */
public val ocamlSpec: LanguageSpec = LanguageSpec(
    identity = LanguageIdentity(
        id = "ocaml",
        displayName = "OCaml",
        extensions = listOf(
            "ml",
            "mli",
        ),
        fileNames = listOf(),
        mimeTypes = listOf(
            "text/x-ocaml",
        ),
        aliases = listOf(
            "ocaml",
        ),
    ),
    lexical = LexicalSpec(
        keywords = setOf(
            "and",
            "as",
            "assert",
            "asr",
            "begin",
            "class",
            "constraint",
            "do",
            "done",
            "downto",
            "else",
            "end",
            "exception",
            "external",
            "false",
            "for",
            "fun",
            "function",
            "functor",
            "if",
            "in",
            "include",
            "inherit",
            "initializer",
            "land",
            "lazy",
            "let",
            "lor",
            "lsl",
            "lsr",
            "lxor",
            "match",
            "method",
            "mod",
            "module",
            "mutable",
            "new",
            "nonrec",
            "object",
            "of",
            "open",
            "or",
            "private",
            "rec",
            "sig",
            "struct",
            "then",
            "to",
            "true",
            "try",
            "type",
            "val",
            "virtual",
            "when",
            "while",
            "with",
        ),
        typeNames = setOf(
            "int",
            "float",
            "bool",
            "char",
            "string",
            "bytes",
            "list",
            "array",
            "option",
            "result",
            "unit",
            "exn",
        ),
        builtins = setOf(
            "print_string",
            "print_endline",
            "printf",
            "List",
            "map",
            "filter",
            "fold_left",
            "Array",
            "map",
            "String",
            "length",
        ),
        operators = listOf(
            "==",
            "<>",
            "<=",
            ">=",
            "&&",
            "||",
            ":=",
            "->",
            "<-",
            "=",
            "<",
            ">",
            "+",
            "-",
            "*",
            "/",
            "%",
            "@",
            "^",
        ),
        lineComments = listOf(),
        blockComments = listOf(
            BlockCommentSpec(
                start = "(*",
                end = "*)",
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
                kind = SymbolKind.MODULE,
                regex = "\\bmodule\\s+([A-Za-z_][A-Za-z0-9_]*)",
                nameGroup = 1,
                description = "OCaml module declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.FUNCTION,
                regex = "^\\s*let\\s+([a-z_][A-Za-z0-9_']*)",
                nameGroup = 1,
                description = "OCaml binding",
            ),
            DeclarationPattern(
                kind = SymbolKind.VARIABLE,
                regex = "\\blet\\s+([A-Za-z_][A-Za-z0-9_]*)",
                nameGroup = 1,
                description = "OCaml variable declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.CONSTANT,
                regex = "\\b([A-Z][A-Z0-9_]{2,})\\s*=",
                nameGroup = 1,
                description = "OCaml constant assignment",
            ),
            DeclarationPattern(
                kind = SymbolKind.MODULE,
                regex = "^\\s*(?:import|use|require|include|using)\\s+([A-Za-z_][A-Za-z0-9_.]*)",
                nameGroup = 1,
                description = "OCaml import",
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
                title = "OCaml function",
                body = listOf(
                    "let \u00241",
                    "  \u00240",
                    "end",
                ),
                description = "Define a OCaml function",
            ),
            SnippetSpec(
                trigger = "if",
                title = "OCaml conditional",
                body = listOf(
                    "if \u00241",
                    "  \u00242",
                    "else",
                    "  \u00240",
                    "end",
                ),
                description = "OCaml if/else",
            ),
            SnippetSpec(
                trigger = "for",
                title = "OCaml loop",
                body = listOf(
                    "for \u00241 in \u00242",
                    "  \u00240",
                    "end",
                ),
                description = "OCaml for loop",
            ),
            SnippetSpec(
                trigger = "class",
                title = "OCaml class",
                body = listOf(
                    "module \u00241",
                    "  \u00240",
                    "end",
                ),
                description = "Define a OCaml class",
            ),
        ),
        diagnosticRules = listOf(
            LanguageDiagnosticRule(
                id = "ocaml-debug-output",
                regex = "\\bprint_endline\\b",
                message = "Debug output via print_endline should not ship in OCaml",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "ocaml-forbidden",
                regex = "Obj\\.magic",
                message = "'Obj.magic' is discouraged in OCaml",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "ocaml-obj-magic",
                regex = "Obj\\.magic",
                message = "Obj.magic breaks type safety",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "ocaml-type-name-case",
                regex = "\\bmodule\\s+[a-z]",
                message = "OCaml type names should start with an uppercase letter",
                severity = Severity.HINT,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "ocaml-todo-marker",
                regex = "\\bTODO\\b",
                message = "Unresolved TODO in OCaml source",
                severity = Severity.INFO,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "ocaml-long-identifier",
                regex = "\\b[A-Za-z_][A-Za-z0-9_]{40,}\\b",
                message = "Identifier longer than 40 characters in OCaml",
                severity = Severity.HINT,
                negated = false,
            ),
        ),
        sampleLines = listOf(
            "module Greeter = struct",
            "  let greet name =",
            "    let message = \"Hello\" in",
            "    message ^ name",
            "end",
        ),
        debugPrintToken = "print_endline",
        forbiddenTokens = listOf(),
    ),
)

/** Grammar sketch for OCaml: declarations, statements and expressions. */
public fun ocamlGrammar(): Grammar = grammar("ocaml", "Program") {
    rule("Program") {
        alt("Declaration", "Program")
        epsilon()
    }
    rule("Declaration") {
        alt("'module'", "Identifier", "Block")
        alt("'let'", "Identifier", "Group", "Block")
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

/** D language definition for the expansion parser catalog. */
public val dlangSpec: LanguageSpec = LanguageSpec(
    identity = LanguageIdentity(
        id = "dlang",
        displayName = "D",
        extensions = listOf(
            "d",
        ),
        fileNames = listOf(),
        mimeTypes = listOf(
            "text/x-dlang",
        ),
        aliases = listOf(
            "dlang",
        ),
    ),
    lexical = LexicalSpec(
        keywords = setOf(
            "abstract",
            "alias",
            "align",
            "asm",
            "assert",
            "auto",
            "body",
            "bool",
            "break",
            "byte",
            "case",
            "cast",
            "catch",
            "cdouble",
            "cent",
            "cfloat",
            "char",
            "class",
            "const",
            "continue",
            "creal",
            "dchar",
            "debug",
            "default",
            "delegate",
            "delete",
            "deprecated",
            "do",
            "double",
            "else",
            "enum",
            "export",
            "extern",
            "false",
            "final",
            "finally",
            "float",
            "for",
            "foreach",
            "foreach_reverse",
            "function",
            "goto",
            "idouble",
            "if",
            "ifloat",
            "immutable",
            "import",
            "in",
            "inout",
            "int",
            "interface",
            "invariant",
            "ireal",
            "is",
            "lazy",
            "long",
            "macro",
            "mixin",
            "module",
            "new",
            "nothrow",
            "null",
            "out",
            "override",
            "package",
            "pragma",
            "private",
            "protected",
            "public",
            "pure",
            "real",
            "ref",
            "return",
            "scope",
            "shared",
            "short",
            "static",
            "struct",
            "super",
            "switch",
            "synchronized",
            "template",
            "this",
            "throw",
            "true",
            "try",
            "typeid",
            "typeof",
            "ubyte",
            "ucent",
            "uint",
            "ulong",
            "union",
            "unittest",
            "ushort",
            "version",
            "void",
            "volatile",
            "wchar",
            "while",
            "with",
            "yield",
        ),
        typeNames = setOf(
            "string",
            "size_t",
            "ptrdiff_t",
            "Object",
            "Exception",
        ),
        builtins = setOf(
            "writeln",
            "writefln",
            "format",
            "map",
            "filter",
            "reduce",
            "sort",
            "array",
            "to",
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
        ),
        lineComments = listOf(
            "//",
        ),
        blockComments = listOf(
            BlockCommentSpec(
                start = "/*",
                end = "*/",
                nested = true,
            ),
            BlockCommentSpec(
                start = "/+",
                end = "+/",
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
        blockStyle = BlockStyle.BRACES,
        declarations = listOf(
            DeclarationPattern(
                kind = SymbolKind.CLASS,
                regex = "\\bstruct\\s+([A-Za-z_][A-Za-z0-9_]*)",
                nameGroup = 1,
                description = "D struct declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.FUNCTION,
                regex = "\\bstring\\s+([a-z_][A-Za-z0-9_]*)\\s*\\(",
                nameGroup = 1,
                description = "D function declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.VARIABLE,
                regex = "\\bauto\\s+([A-Za-z_][A-Za-z0-9_]*)",
                nameGroup = 1,
                description = "D variable declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.CONSTANT,
                regex = "\\b([A-Z][A-Z0-9_]{2,})\\s*=",
                nameGroup = 1,
                description = "D constant assignment",
            ),
            DeclarationPattern(
                kind = SymbolKind.MODULE,
                regex = "^\\s*(?:import|use|require|include|using)\\s+([A-Za-z_][A-Za-z0-9_.]*)",
                nameGroup = 1,
                description = "D import",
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
                title = "D function",
                body = listOf(
                    "string \u00241(\u00242) {",
                    "    \u00240",
                    "}",
                ),
                description = "Define a D function",
            ),
            SnippetSpec(
                trigger = "if",
                title = "D conditional",
                body = listOf(
                    "if (\u00241) {",
                    "    \u00242",
                    "} else {",
                    "    \u00240",
                    "}",
                ),
                description = "D if/else",
            ),
            SnippetSpec(
                trigger = "for",
                title = "D loop",
                body = listOf(
                    "for (\u00241) {",
                    "    \u00240",
                    "}",
                ),
                description = "D for loop",
            ),
            SnippetSpec(
                trigger = "class",
                title = "D class",
                body = listOf(
                    "struct \u00241 {",
                    "    \u00240",
                    "}",
                ),
                description = "Define a D class",
            ),
        ),
        diagnosticRules = listOf(
            LanguageDiagnosticRule(
                id = "dlang-debug-output",
                regex = "\\bwriteln\\b",
                message = "Debug output via writeln should not ship in D",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "dlang-forbidden",
                regex = "goto",
                message = "'goto' is discouraged in D",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "d-goto",
                regex = "\\bgoto\\b",
                message = "goto obscures control flow",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "dlang-type-name-case",
                regex = "\\bstruct\\s+[a-z]",
                message = "D type names should start with an uppercase letter",
                severity = Severity.HINT,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "dlang-empty-block",
                regex = "\\{\\s*\\}",
                message = "Empty block in D; add a comment or remove it",
                severity = Severity.HINT,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "dlang-long-identifier",
                regex = "\\b[A-Za-z_][A-Za-z0-9_]{40,}\\b",
                message = "Identifier longer than 40 characters in D",
                severity = Severity.HINT,
                negated = false,
            ),
        ),
        sampleLines = listOf(
            "import std.stdio;",
            "struct Greeter {",
            "    string greet() {",
            "        return \"Hello\";",
            "    }",
            "}",
        ),
        debugPrintToken = "writeln",
        forbiddenTokens = listOf(
            "goto",
        ),
    ),
)

/** Grammar sketch for D: declarations, statements and expressions. */
public fun dlangGrammar(): Grammar = grammar("dlang", "Program") {
    rule("Program") {
        alt("Declaration", "Program")
        epsilon()
    }
    rule("Declaration") {
        alt("'struct'", "Identifier", "Block")
        alt("'string'", "Identifier", "Group", "Block")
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

/** Gleam language definition for the expansion parser catalog. */
public val gleamSpec: LanguageSpec = LanguageSpec(
    identity = LanguageIdentity(
        id = "gleam",
        displayName = "Gleam",
        extensions = listOf(
            "gleam",
        ),
        fileNames = listOf(),
        mimeTypes = listOf(
            "text/x-gleam",
        ),
        aliases = listOf(
            "gleam",
        ),
    ),
    lexical = LexicalSpec(
        keywords = setOf(
            "as",
            "assert",
            "auto",
            "case",
            "const",
            "delegate",
            "derive",
            "echo",
            "else",
            "external",
            "fn",
            "if",
            "implement",
            "import",
            "let",
            "macro",
            "opaque",
            "panic",
            "pub",
            "rescue",
            "test",
            "todo",
            "type",
            "use",
        ),
        typeNames = setOf(
            "Int",
            "Float",
            "String",
            "Bool",
            "List",
            "Result",
            "Option",
            "BitArray",
            "UtfCodepoint",
        ),
        builtins = setOf(
            "io",
            "println",
            "string",
            "append",
            "list",
            "map",
            "filter",
            "fold",
            "int",
            "to_string",
        ),
        operators = listOf(
            "==",
            "!=",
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
        ),
        lineComments = listOf(
            "//",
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
        blockStyle = BlockStyle.BRACES,
        declarations = listOf(
            DeclarationPattern(
                kind = SymbolKind.CLASS,
                regex = "\\btype\\s+([A-Za-z_][A-Za-z0-9_]*)",
                nameGroup = 1,
                description = "Gleam type declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.FUNCTION,
                regex = "\\bfn\\s+([A-Za-z_][A-Za-z0-9_]*)",
                nameGroup = 1,
                description = "Gleam function declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.VARIABLE,
                regex = "\\blet\\s+([A-Za-z_][A-Za-z0-9_]*)",
                nameGroup = 1,
                description = "Gleam variable declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.CONSTANT,
                regex = "\\b([A-Z][A-Z0-9_]{2,})\\s*=",
                nameGroup = 1,
                description = "Gleam constant assignment",
            ),
            DeclarationPattern(
                kind = SymbolKind.MODULE,
                regex = "^\\s*(?:import|use|require|include|using)\\s+([A-Za-z_][A-Za-z0-9_.]*)",
                nameGroup = 1,
                description = "Gleam import",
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
                title = "Gleam function",
                body = listOf(
                    "fn \u00241(\u00242) {",
                    "    \u00240",
                    "}",
                ),
                description = "Define a Gleam function",
            ),
            SnippetSpec(
                trigger = "if",
                title = "Gleam conditional",
                body = listOf(
                    "if (\u00241) {",
                    "    \u00242",
                    "} else {",
                    "    \u00240",
                    "}",
                ),
                description = "Gleam if/else",
            ),
            SnippetSpec(
                trigger = "for",
                title = "Gleam loop",
                body = listOf(
                    "for (\u00241) {",
                    "    \u00240",
                    "}",
                ),
                description = "Gleam for loop",
            ),
            SnippetSpec(
                trigger = "class",
                title = "Gleam class",
                body = listOf(
                    "type \u00241 {",
                    "    \u00240",
                    "}",
                ),
                description = "Define a Gleam class",
            ),
        ),
        diagnosticRules = listOf(
            LanguageDiagnosticRule(
                id = "gleam-debug-output",
                regex = "\\bprintln\\b",
                message = "Debug output via println should not ship in Gleam",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "gleam-forbidden",
                regex = "panic",
                message = "'panic' is discouraged in Gleam",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "gleam-panic",
                regex = "\\bpanic\\b",
                message = "panic crashes the process; return a Result",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "gleam-type-name-case",
                regex = "\\btype\\s+[a-z]",
                message = "Gleam type names should start with an uppercase letter",
                severity = Severity.HINT,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "gleam-empty-block",
                regex = "\\{\\s*\\}",
                message = "Empty block in Gleam; add a comment or remove it",
                severity = Severity.HINT,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "gleam-long-identifier",
                regex = "\\b[A-Za-z_][A-Za-z0-9_]{40,}\\b",
                message = "Identifier longer than 40 characters in Gleam",
                severity = Severity.HINT,
                negated = false,
            ),
        ),
        sampleLines = listOf(
            "import gleam/io",
            "pub type Greeter {",
            "  Greeter(name: String)",
            "}",
            "pub fn greet(greeter: Greeter) -> String {",
            "  \"Hello \" <> greeter.name",
            "}",
        ),
        debugPrintToken = "println",
        forbiddenTokens = listOf(
            "panic",
        ),
    ),
)

/** Grammar sketch for Gleam: declarations, statements and expressions. */
public fun gleamGrammar(): Grammar = grammar("gleam", "Program") {
    rule("Program") {
        alt("Declaration", "Program")
        epsilon()
    }
    rule("Declaration") {
        alt("'type'", "Identifier", "Block")
        alt("'fn'", "Identifier", "Group", "Block")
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

/** Odin language definition for the expansion parser catalog. */
public val odinSpec: LanguageSpec = LanguageSpec(
    identity = LanguageIdentity(
        id = "odin",
        displayName = "Odin",
        extensions = listOf(
            "odin",
        ),
        fileNames = listOf(),
        mimeTypes = listOf(
            "text/x-odin",
        ),
        aliases = listOf(
            "odin",
        ),
    ),
    lexical = LexicalSpec(
        keywords = setOf(
            "package",
            "import",
            "foreign",
            "export",
            "proc",
            "struct",
            "union",
            "enum",
            "bit_set",
            "map",
            "dynamic",
            "distinct",
            "typeid",
            "using",
            "when",
            "where",
            "if",
            "else",
            "for",
            "switch",
            "case",
            "fallthrough",
            "break",
            "continue",
            "return",
            "defer",
            "goto",
            "fallthrough",
            "or_return",
            "or_else",
            "or_break",
            "or_continue",
            "context",
            "transmute",
            "cast",
            "auto_cast",
            "inline",
            "no_inline",
            "size_of",
            "align_of",
            "offset_of",
            "type_of",
            "len",
            "cap",
            "append",
            "delete",
            "make",
            "new",
            "free",
        ),
        typeNames = setOf(
            "int",
            "i8",
            "i16",
            "i32",
            "i64",
            "i128",
            "uint",
            "u8",
            "u16",
            "u32",
            "u64",
            "uintptr",
            "f16",
            "f32",
            "f64",
            "bool",
            "b8",
            "b16",
            "b32",
            "b64",
            "string",
            "cstring",
            "rune",
            "byte",
            "rawptr",
            "any",
        ),
        builtins = setOf(
            "fmt",
            "println",
            "print",
            "panic",
            "assert",
        ),
        operators = listOf(
            "==",
            "!=",
            "<=",
            ">=",
            "&&",
            "||",
            "+=",
            "-=",
            "*=",
            "/=",
            "%=",
            ":=",
            "::",
            "->",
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
            ".",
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
                regex = "^([A-Z]\\w*)\\s*::\\s*struct",
                nameGroup = 1,
                description = "Odin struct",
            ),
            DeclarationPattern(
                kind = SymbolKind.FUNCTION,
                regex = "^([a-z_]\\w*)\\s*::\\s*proc",
                nameGroup = 1,
                description = "Odin procedure",
            ),
            DeclarationPattern(
                kind = SymbolKind.MODULE,
                regex = "^package\\s+(\\w+)",
                nameGroup = 1,
                description = "Odin package",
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
                title = "Odin function",
                body = listOf(
                    "proc \u00241(\u00242) {",
                    "    \u00240",
                    "}",
                ),
                description = "Define a Odin function",
            ),
            SnippetSpec(
                trigger = "if",
                title = "Odin conditional",
                body = listOf(
                    "if (\u00241) {",
                    "    \u00242",
                    "} else {",
                    "    \u00240",
                    "}",
                ),
                description = "Odin if/else",
            ),
            SnippetSpec(
                trigger = "for",
                title = "Odin loop",
                body = listOf(
                    "for (\u00241) {",
                    "    \u00240",
                    "}",
                ),
                description = "Odin for loop",
            ),
            SnippetSpec(
                trigger = "class",
                title = "Odin class",
                body = listOf(
                    "struct \u00241 {",
                    "    \u00240",
                    "}",
                ),
                description = "Define a Odin class",
            ),
        ),
        diagnosticRules = listOf(
            LanguageDiagnosticRule(
                id = "odin-debug-output",
                regex = "\\bprintln\\b",
                message = "Debug output via println should not ship in Odin",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "odin-forbidden",
                regex = "goto",
                message = "'goto' is discouraged in Odin",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "odin-goto",
                regex = "\\bgoto\\b",
                message = "goto obscures control flow",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "odin-type-name-case",
                regex = "\\bstruct\\s+[a-z]",
                message = "Odin type names should start with an uppercase letter",
                severity = Severity.HINT,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "odin-empty-block",
                regex = "\\{\\s*\\}",
                message = "Empty block in Odin; add a comment or remove it",
                severity = Severity.HINT,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "odin-long-identifier",
                regex = "\\b[A-Za-z_][A-Za-z0-9_]{40,}\\b",
                message = "Identifier longer than 40 characters in Odin",
                severity = Severity.HINT,
                negated = false,
            ),
        ),
        sampleLines = listOf(
            "package main",
            "import \"core:fmt\"",
            "Greeter :: struct {",
            "    name: string,",
            "}",
            "greet :: proc(g: Greeter) -> string {",
            "    return \"Hello\"",
            "}",
        ),
        debugPrintToken = "println",
        forbiddenTokens = listOf(
            "goto",
        ),
    ),
)

/** Grammar sketch for Odin: declarations, statements and expressions. */
public fun odinGrammar(): Grammar = grammar("odin", "Program") {
    rule("Program") {
        alt("Declaration", "Program")
        epsilon()
    }
    rule("Declaration") {
        alt("'struct'", "Identifier", "Block")
        alt("'proc'", "Identifier", "Group", "Block")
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
