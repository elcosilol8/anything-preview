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

/** Clojure language definition for the expansion parser catalog. */
public val clojureSpec: LanguageSpec = LanguageSpec(
    identity = LanguageIdentity(
        id = "clojure",
        displayName = "Clojure",
        extensions = listOf(
            "clj",
            "cljs",
            "cljc",
            "edn",
        ),
        fileNames = listOf(),
        mimeTypes = listOf(
            "text/x-clojure",
        ),
        aliases = listOf(
            "clojure",
        ),
    ),
    lexical = LexicalSpec(
        keywords = setOf(
            "def",
            "defn",
            "defmacro",
            "defmethod",
            "defmulti",
            "defprotocol",
            "defrecord",
            "deftype",
            "defonce",
            "let",
            "loop",
            "recur",
            "if",
            "if-not",
            "when",
            "when-not",
            "cond",
            "case",
            "and",
            "or",
            "not",
            "fn",
            "quote",
            "var",
            "throw",
            "try",
            "catch",
            "finally",
            "new",
            "set!",
            "ns",
            "in-ns",
            "refer",
            "require",
            "import",
            "use",
            "alias",
        ),
        typeNames = setOf(
            "String",
            "Long",
            "Double",
            "Boolean",
            "Keyword",
            "Symbol",
            "PersistentVector",
            "PersistentHashMap",
            "IPersistentCollection",
        ),
        builtins = setOf(
            "println",
            "prn",
            "map",
            "filter",
            "reduce",
            "into",
            "assoc",
            "dissoc",
            "get-in",
            "update-in",
            "str",
            "keyword",
            "symbol",
        ),
        operators = listOf(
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
            ";",
        ),
        blockComments = listOf(),
        strings = listOf(
            StringSpec(
                quote = "\"",
                multiline = false,
                escapes = true,
                prefixes = listOf(),
            ),
        ),
        caseSensitive = true,
    ),
    structure = StructureSpec(
        blockStyle = BlockStyle.NONE,
        declarations = listOf(
            DeclarationPattern(
                kind = SymbolKind.MODULE,
                regex = "\\bns\\s+([A-Za-z_][A-Za-z0-9_]*)",
                nameGroup = 1,
                description = "Clojure ns declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.FUNCTION,
                regex = "\\(defn\\s+([A-Za-z_][A-Za-z0-9_-]*)",
                nameGroup = 1,
                description = "Clojure function definition",
            ),
            DeclarationPattern(
                kind = SymbolKind.VARIABLE,
                regex = "\\blet\\s+([A-Za-z_][A-Za-z0-9_]*)",
                nameGroup = 1,
                description = "Clojure variable declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.CONSTANT,
                regex = "\\b([A-Z][A-Z0-9_]{2,})\\s*=",
                nameGroup = 1,
                description = "Clojure constant assignment",
            ),
            DeclarationPattern(
                kind = SymbolKind.MODULE,
                regex = "^\\s*(?:import|use|require|include|using)\\s+([A-Za-z_][A-Za-z0-9_.]*)",
                nameGroup = 1,
                description = "Clojure import",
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
                trigger = "section",
                title = "Clojure section",
                body = listOf(
                    "\u00241",
                    "\u00240",
                ),
                description = "Insert a Clojure section",
            ),
            SnippetSpec(
                trigger = "entry",
                title = "Clojure entry",
                body = listOf(
                    "\u00241 = \u00242",
                    "\u00240",
                ),
                description = "Insert a Clojure entry",
            ),
            SnippetSpec(
                trigger = "comment",
                title = "Clojure comment",
                body = listOf(
                    "# \u00241",
                    "\u00240",
                ),
                description = "Insert a Clojure comment",
            ),
            SnippetSpec(
                trigger = "block",
                title = "Clojure block",
                body = listOf(
                    "\u00241 {",
                    "  \u00240",
                    "}",
                ),
                description = "Insert a Clojure block",
            ),
        ),
        diagnosticRules = listOf(
            LanguageDiagnosticRule(
                id = "clojure-debug-output",
                regex = "\\bprintln\\b",
                message = "Debug output via println should not ship in Clojure",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "clojure-forbidden",
                regex = "eval",
                message = "'eval' is discouraged in Clojure",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "clojure-eval",
                regex = "\\(eval\\s",
                message = "eval defeats static analysis",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "clojure-todo-marker",
                regex = "\\bTODO\\b",
                message = "Unresolved TODO in Clojure source",
                severity = Severity.INFO,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "clojure-long-identifier",
                regex = "\\b[A-Za-z_][A-Za-z0-9_]{40,}\\b",
                message = "Identifier longer than 40 characters in Clojure",
                severity = Severity.HINT,
                negated = false,
            ),
        ),
        sampleLines = listOf(
            "(ns greeter)",
            "(defn greet [name]",
            "  (let [message \"Hello\"]",
            "    (str message name)))",
        ),
        debugPrintToken = "println",
        forbiddenTokens = listOf(
            "eval",
        ),
    ),
)

/** Grammar sketch for Clojure: declarations, statements and expressions. */
public fun clojureGrammar(): Grammar = grammar("clojure", "Program") {
    rule("Program") {
        alt("Declaration", "Program")
        epsilon()
    }
    rule("Declaration") {
        alt("'ns'", "Identifier", "Block")
        alt("'defn'", "Identifier", "Group", "Block")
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

/** F# language definition for the expansion parser catalog. */
public val fsharpSpec: LanguageSpec = LanguageSpec(
    identity = LanguageIdentity(
        id = "fsharp",
        displayName = "F#",
        extensions = listOf(
            "fs",
            "fsx",
            "fsi",
        ),
        fileNames = listOf(),
        mimeTypes = listOf(
            "text/x-fsharp",
        ),
        aliases = listOf(
            "fsharp",
        ),
    ),
    lexical = LexicalSpec(
        keywords = setOf(
            "abstract",
            "and",
            "as",
            "assert",
            "base",
            "begin",
            "class",
            "default",
            "delegate",
            "do",
            "done",
            "downcast",
            "downto",
            "elif",
            "else",
            "end",
            "exception",
            "extern",
            "false",
            "finally",
            "fixed",
            "for",
            "fun",
            "function",
            "global",
            "if",
            "in",
            "inherit",
            "inline",
            "interface",
            "internal",
            "lazy",
            "let",
            "match",
            "member",
            "module",
            "mutable",
            "namespace",
            "new",
            "not",
            "null",
            "of",
            "open",
            "or",
            "override",
            "private",
            "public",
            "rec",
            "return",
            "select",
            "static",
            "struct",
            "then",
            "to",
            "true",
            "try",
            "type",
            "upcast",
            "use",
            "val",
            "void",
            "when",
            "while",
            "with",
            "yield",
            "async",
            "await",
        ),
        typeNames = setOf(
            "int",
            "int64",
            "float",
            "bool",
            "string",
            "char",
            "list",
            "array",
            "seq",
            "option",
            "Result",
            "Async",
            "Map",
            "Set",
        ),
        builtins = setOf(
            "printfn",
            "sprintf",
            "List",
            "map",
            "filter",
            "fold",
            "Seq",
            "map",
            "Array",
            "map",
        ),
        operators = listOf(
            "==",
            "<>",
            "<=",
            ">=",
            "&&",
            "||",
            "|>",
            ">>",
            "<<",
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
        ),
        lineComments = listOf(
            "//",
        ),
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
        blockStyle = BlockStyle.INDENTATION,
        declarations = listOf(
            DeclarationPattern(
                kind = SymbolKind.CLASS,
                regex = "\\btype\\s+([A-Za-z_][A-Za-z0-9_]*)",
                nameGroup = 1,
                description = "F# type declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.FUNCTION,
                regex = "^\\s*let\\s+([a-z_][A-Za-z0-9_']*)",
                nameGroup = 1,
                description = "F# binding",
            ),
            DeclarationPattern(
                kind = SymbolKind.VARIABLE,
                regex = "\\blet\\s+([A-Za-z_][A-Za-z0-9_]*)",
                nameGroup = 1,
                description = "F# variable declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.CONSTANT,
                regex = "\\b([A-Z][A-Z0-9_]{2,})\\s*=",
                nameGroup = 1,
                description = "F# constant assignment",
            ),
            DeclarationPattern(
                kind = SymbolKind.MODULE,
                regex = "^\\s*(?:import|use|require|include|using)\\s+([A-Za-z_][A-Za-z0-9_.]*)",
                nameGroup = 1,
                description = "F# import",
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
                title = "F# function",
                body = listOf(
                    "let \u00241(\u00242):",
                    "    \u00240",
                ),
                description = "Define a F# function",
            ),
            SnippetSpec(
                trigger = "if",
                title = "F# conditional",
                body = listOf(
                    "if \u00241:",
                    "    \u00242",
                    "else:",
                    "    \u00240",
                ),
                description = "F# if/else",
            ),
            SnippetSpec(
                trigger = "for",
                title = "F# loop",
                body = listOf(
                    "for \u00241 in \u00242:",
                    "    \u00240",
                ),
                description = "F# for loop",
            ),
            SnippetSpec(
                trigger = "class",
                title = "F# class",
                body = listOf(
                    "type \u00241:",
                    "    \u00240",
                ),
                description = "Define a F# class",
            ),
        ),
        diagnosticRules = listOf(
            LanguageDiagnosticRule(
                id = "fsharp-debug-output",
                regex = "\\bprintfn\\b",
                message = "Debug output via printfn should not ship in F#",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "fsharp-forbidden",
                regex = "mutable",
                message = "'mutable' is discouraged in F#",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "fsharp-mutable",
                regex = "\\bmutable\\b",
                message = "Prefer immutable bindings where possible",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "fsharp-type-name-case",
                regex = "\\btype\\s+[a-z]",
                message = "F# type names should start with an uppercase letter",
                severity = Severity.HINT,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "fsharp-pass-only",
                regex = "^\\s*pass\\s*\u0024",
                message = "pass-only body in F# is probably unfinished",
                severity = Severity.HINT,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "fsharp-long-identifier",
                regex = "\\b[A-Za-z_][A-Za-z0-9_]{40,}\\b",
                message = "Identifier longer than 40 characters in F#",
                severity = Severity.HINT,
                negated = false,
            ),
        ),
        sampleLines = listOf(
            "module Greeter",
            "type Greeter = { Name: string }",
            "let greet greeter =",
            "    \"Hello \" + greeter.Name",
        ),
        debugPrintToken = "printfn",
        forbiddenTokens = listOf(
            "mutable",
        ),
    ),
)

/** Grammar sketch for F#: declarations, statements and expressions. */
public fun fsharpGrammar(): Grammar = grammar("fsharp", "Program") {
    rule("Program") {
        alt("Declaration", "Program")
        epsilon()
    }
    rule("Declaration") {
        alt("'type'", "Identifier", "Block")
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

/** Visual Basic language definition for the expansion parser catalog. */
public val visualbasicSpec: LanguageSpec = LanguageSpec(
    identity = LanguageIdentity(
        id = "visualbasic",
        displayName = "Visual Basic",
        extensions = listOf(
            "vb",
        ),
        fileNames = listOf(),
        mimeTypes = listOf(
            "text/x-visualbasic",
        ),
        aliases = listOf(
            "visualbasic",
        ),
    ),
    lexical = LexicalSpec(
        keywords = setOf(
            "AddHandler",
            "AddressOf",
            "Alias",
            "And",
            "AndAlso",
            "As",
            "Boolean",
            "ByRef",
            "Byte",
            "ByVal",
            "Call",
            "Case",
            "Catch",
            "CBool",
            "CByte",
            "CChar",
            "CDate",
            "CDbl",
            "CDec",
            "Char",
            "CInt",
            "Class",
            "CLng",
            "CObj",
            "Const",
            "Continue",
            "CSByte",
            "CShort",
            "CSng",
            "CStr",
            "CType",
            "Date",
            "Decimal",
            "Declare",
            "Default",
            "Delegate",
            "Dim",
            "DirectCast",
            "Do",
            "Double",
            "Each",
            "Else",
            "ElseIf",
            "End",
            "Enum",
            "Erase",
            "Error",
            "Event",
            "Exit",
            "False",
            "Finally",
            "For",
            "Friend",
            "Function",
            "Get",
            "GetType",
            "GoTo",
            "Handles",
            "If",
            "Implements",
            "Imports",
            "In",
            "Inherits",
            "Integer",
            "Interface",
            "Is",
            "IsNot",
            "Let",
            "Lib",
            "Like",
            "Long",
            "Loop",
            "Me",
            "Mod",
            "Module",
            "MustInherit",
            "MustOverride",
            "MyBase",
            "MyClass",
            "Namespace",
            "Narrowing",
            "New",
            "Next",
            "Not",
            "Nothing",
            "NotInheritable",
            "NotOverridable",
            "Object",
            "Of",
            "Off",
            "On",
            "Operator",
            "Option",
            "Optional",
            "Or",
            "OrElse",
            "Out",
            "Overloads",
            "Overridable",
            "Overrides",
            "ParamArray",
            "Partial",
            "Private",
            "Property",
            "Protected",
            "Public",
            "RaiseEvent",
            "ReadOnly",
            "ReDim",
            "REM",
            "RemoveHandler",
            "Resume",
            "Return",
            "SByte",
            "Select",
            "Set",
            "Shadows",
            "Shared",
            "Short",
            "Single",
            "Static",
            "Step",
            "Stop",
            "String",
            "Structure",
            "Sub",
            "SyncLock",
            "Then",
            "Throw",
            "To",
            "True",
            "Try",
            "TryCast",
            "TypeOf",
            "UInteger",
            "ULong",
            "UShort",
            "Using",
            "Variant",
            "Wend",
            "When",
            "While",
            "Widening",
            "With",
            "WithEvents",
            "WriteOnly",
            "Xor",
            "Yield",
        ),
        typeNames = setOf(
            "List",
            "Dictionary",
            "DateTime",
        ),
        builtins = setOf(
            "Console",
            "WriteLine",
            "MsgBox",
            "Len",
            "Trim",
            "UCase",
            "LCase",
            "Val",
            "Str",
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
            "'",
        ),
        blockComments = listOf(),
        strings = listOf(
            StringSpec(
                quote = "\"",
                multiline = false,
                escapes = false,
                prefixes = listOf(),
            ),
        ),
        caseSensitive = false,
    ),
    structure = StructureSpec(
        blockStyle = BlockStyle.END_KEYWORD,
        declarations = listOf(
            DeclarationPattern(
                kind = SymbolKind.CLASS,
                regex = "\\bClass\\s+([A-Za-z_][A-Za-z0-9_]*)",
                nameGroup = 1,
                description = "Visual Basic class declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.FUNCTION,
                regex = "\\bFunction\\s+([a-z_][A-Za-z0-9_]*)\\s*\\(",
                nameGroup = 1,
                description = "Visual Basic function declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.VARIABLE,
                regex = "\\bDim\\s+([A-Za-z_][A-Za-z0-9_]*)",
                nameGroup = 1,
                description = "Visual Basic variable declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.CONSTANT,
                regex = "\\b([A-Z][A-Z0-9_]{2,})\\s*=",
                nameGroup = 1,
                description = "Visual Basic constant assignment",
            ),
            DeclarationPattern(
                kind = SymbolKind.MODULE,
                regex = "^\\s*(?:import|use|require|include|using)\\s+([A-Za-z_][A-Za-z0-9_.]*)",
                nameGroup = 1,
                description = "Visual Basic import",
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
                title = "Visual Basic function",
                body = listOf(
                    "Function \u00241",
                    "  \u00240",
                    "end",
                ),
                description = "Define a Visual Basic function",
            ),
            SnippetSpec(
                trigger = "if",
                title = "Visual Basic conditional",
                body = listOf(
                    "if \u00241",
                    "  \u00242",
                    "else",
                    "  \u00240",
                    "end",
                ),
                description = "Visual Basic if/else",
            ),
            SnippetSpec(
                trigger = "for",
                title = "Visual Basic loop",
                body = listOf(
                    "for \u00241 in \u00242",
                    "  \u00240",
                    "end",
                ),
                description = "Visual Basic for loop",
            ),
            SnippetSpec(
                trigger = "class",
                title = "Visual Basic class",
                body = listOf(
                    "Class \u00241",
                    "  \u00240",
                    "end",
                ),
                description = "Define a Visual Basic class",
            ),
        ),
        diagnosticRules = listOf(
            LanguageDiagnosticRule(
                id = "visualbasic-debug-output",
                regex = "\\bWriteLine\\b",
                message = "Debug output via WriteLine should not ship in Visual Basic",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "visualbasic-forbidden",
                regex = "GoTo",
                message = "'GoTo' is discouraged in Visual Basic",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "vb-goto",
                regex = "\\bGoTo\\b",
                message = "GoTo obscures control flow",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "visualbasic-type-name-case",
                regex = "\\bClass\\s+[a-z]",
                message = "Visual Basic type names should start with an uppercase letter",
                severity = Severity.HINT,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "visualbasic-todo-marker",
                regex = "\\bTODO\\b",
                message = "Unresolved TODO in Visual Basic source",
                severity = Severity.INFO,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "visualbasic-long-identifier",
                regex = "\\b[A-Za-z_][A-Za-z0-9_]{40,}\\b",
                message = "Identifier longer than 40 characters in Visual Basic",
                severity = Severity.HINT,
                negated = false,
            ),
        ),
        sampleLines = listOf(
            "Public Class Greeter",
            "    Public Function Greet() As String",
            "        Dim message As String = \"Hello\"",
            "        Return message",
            "    End Function",
            "End Class",
        ),
        debugPrintToken = "WriteLine",
        forbiddenTokens = listOf(
            "GoTo",
        ),
    ),
)

/** Grammar sketch for Visual Basic: declarations, statements and expressions. */
public fun visualbasicGrammar(): Grammar = grammar("visualbasic", "Program") {
    rule("Program") {
        alt("Declaration", "Program")
        epsilon()
    }
    rule("Declaration") {
        alt("'Class'", "Identifier", "Block")
        alt("'Function'", "Identifier", "Group", "Block")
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

/** Pascal language definition for the expansion parser catalog. */
public val pascalSpec: LanguageSpec = LanguageSpec(
    identity = LanguageIdentity(
        id = "pascal",
        displayName = "Pascal",
        extensions = listOf(
            "pas",
            "pp",
            "inc",
        ),
        fileNames = listOf(),
        mimeTypes = listOf(
            "text/x-pascal",
        ),
        aliases = listOf(
            "pascal",
        ),
    ),
    lexical = LexicalSpec(
        keywords = setOf(
            "absolute",
            "abstract",
            "and",
            "array",
            "as",
            "asm",
            "assembler",
            "at",
            "automated",
            "begin",
            "case",
            "cdecl",
            "class",
            "const",
            "constructor",
            "contains",
            "default",
            "deprecated",
            "destructor",
            "dispid",
            "div",
            "do",
            "downto",
            "dynamic",
            "else",
            "end",
            "except",
            "experimental",
            "export",
            "exports",
            "external",
            "far",
            "file",
            "finalization",
            "finally",
            "for",
            "forward",
            "function",
            "goto",
            "if",
            "implementation",
            "implements",
            "in",
            "index",
            "inherited",
            "initialization",
            "inline",
            "interface",
            "is",
            "label",
            "library",
            "local",
            "message",
            "mod",
            "name",
            "near",
            "nil",
            "nodefault",
            "not",
            "object",
            "of",
            "oldfpccall",
            "on",
            "operator",
            "or",
            "out",
            "overload",
            "override",
            "package",
            "packed",
            "pascal",
            "platform",
            "private",
            "procedure",
            "program",
            "property",
            "protected",
            "public",
            "published",
            "raise",
            "read",
            "readonly",
            "record",
            "register",
            "reintroduce",
            "repeat",
            "requires",
            "resident",
            "resourcestring",
            "safecall",
            "sealed",
            "set",
            "shl",
            "shr",
            "static",
            "stdcall",
            "stored",
            "strict",
            "string",
            "then",
            "threadvar",
            "to",
            "try",
            "type",
            "unit",
            "unsafe",
            "until",
            "uses",
            "var",
            "virtual",
            "while",
            "write",
            "writeonly",
            "xor",
        ),
        typeNames = setOf(
            "Integer",
            "LongInt",
            "Int64",
            "Real",
            "Double",
            "Boolean",
            "Char",
            "String",
            "Byte",
            "Word",
            "Cardinal",
            "Pointer",
            "TObject",
        ),
        builtins = setOf(
            "WriteLn",
            "ReadLn",
            "Length",
            "SetLength",
            "Inc",
            "Dec",
            "Ord",
            "Chr",
            "IntToStr",
            "StrToInt",
        ),
        operators = listOf(
            ":=",
            "<=",
            ">=",
            "<>",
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
            ".",
        ),
        lineComments = listOf(
            "//",
        ),
        blockComments = listOf(
            BlockCommentSpec(
                start = "{",
                end = "}",
                nested = false,
            ),
            BlockCommentSpec(
                start = "(*",
                end = "*)",
                nested = false,
            ),
        ),
        strings = listOf(
            StringSpec(
                quote = "'",
                multiline = false,
                escapes = false,
                prefixes = listOf(),
            ),
        ),
        caseSensitive = false,
    ),
    structure = StructureSpec(
        blockStyle = BlockStyle.END_KEYWORD,
        declarations = listOf(
            DeclarationPattern(
                kind = SymbolKind.MODULE,
                regex = "\\bunit\\s+([A-Za-z_][A-Za-z0-9_]*)",
                nameGroup = 1,
                description = "Pascal unit declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.FUNCTION,
                regex = "\\bfunction\\s+([A-Za-z_][A-Za-z0-9_]*)",
                nameGroup = 1,
                description = "Pascal function declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.VARIABLE,
                regex = "\\bResult\\s+([A-Za-z_][A-Za-z0-9_]*)",
                nameGroup = 1,
                description = "Pascal variable declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.CONSTANT,
                regex = "\\b([A-Z][A-Z0-9_]{2,})\\s*=",
                nameGroup = 1,
                description = "Pascal constant assignment",
            ),
            DeclarationPattern(
                kind = SymbolKind.MODULE,
                regex = "^\\s*(?:import|use|require|include|using)\\s+([A-Za-z_][A-Za-z0-9_.]*)",
                nameGroup = 1,
                description = "Pascal import",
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
                title = "Pascal function",
                body = listOf(
                    "function \u00241",
                    "  \u00240",
                    "end",
                ),
                description = "Define a Pascal function",
            ),
            SnippetSpec(
                trigger = "if",
                title = "Pascal conditional",
                body = listOf(
                    "if \u00241",
                    "  \u00242",
                    "else",
                    "  \u00240",
                    "end",
                ),
                description = "Pascal if/else",
            ),
            SnippetSpec(
                trigger = "for",
                title = "Pascal loop",
                body = listOf(
                    "for \u00241 in \u00242",
                    "  \u00240",
                    "end",
                ),
                description = "Pascal for loop",
            ),
            SnippetSpec(
                trigger = "class",
                title = "Pascal class",
                body = listOf(
                    "unit \u00241",
                    "  \u00240",
                    "end",
                ),
                description = "Define a Pascal class",
            ),
        ),
        diagnosticRules = listOf(
            LanguageDiagnosticRule(
                id = "pascal-debug-output",
                regex = "\\bWriteLn\\b",
                message = "Debug output via WriteLn should not ship in Pascal",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "pascal-forbidden",
                regex = "goto",
                message = "'goto' is discouraged in Pascal",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "pascal-goto",
                regex = "\\bgoto\\b",
                message = "goto obscures control flow",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "pascal-type-name-case",
                regex = "\\bunit\\s+[a-z]",
                message = "Pascal type names should start with an uppercase letter",
                severity = Severity.HINT,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "pascal-todo-marker",
                regex = "\\bTODO\\b",
                message = "Unresolved TODO in Pascal source",
                severity = Severity.INFO,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "pascal-long-identifier",
                regex = "\\b[A-Za-z_][A-Za-z0-9_]{40,}\\b",
                message = "Identifier longer than 40 characters in Pascal",
                severity = Severity.HINT,
                negated = false,
            ),
        ),
        sampleLines = listOf(
            "unit Greeter;",
            "interface",
            "function Greet: string;",
            "implementation",
            "function Greet: string;",
            "begin",
            "  Result := 'Hello';",
            "end;",
            "end.",
        ),
        debugPrintToken = "WriteLn",
        forbiddenTokens = listOf(
            "goto",
        ),
    ),
)

/** Grammar sketch for Pascal: declarations, statements and expressions. */
public fun pascalGrammar(): Grammar = grammar("pascal", "Program") {
    rule("Program") {
        alt("Declaration", "Program")
        epsilon()
    }
    rule("Declaration") {
        alt("'unit'", "Identifier", "Block")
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
