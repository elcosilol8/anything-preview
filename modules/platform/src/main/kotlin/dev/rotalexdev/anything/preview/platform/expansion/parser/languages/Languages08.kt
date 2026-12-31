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

/** Fortran language definition for the expansion parser catalog. */
public val fortranSpec: LanguageSpec = LanguageSpec(
    identity = LanguageIdentity(
        id = "fortran",
        displayName = "Fortran",
        extensions = listOf(
            "f90",
            "f95",
            "f03",
            "f08",
            "for",
            "f",
        ),
        fileNames = listOf(),
        mimeTypes = listOf(
            "text/x-fortran",
        ),
        aliases = listOf(
            "fortran",
        ),
    ),
    lexical = LexicalSpec(
        keywords = setOf(
            "program",
            "end",
            "subroutine",
            "function",
            "module",
            "use",
            "implicit",
            "none",
            "integer",
            "real",
            "double",
            "precision",
            "complex",
            "logical",
            "character",
            "parameter",
            "dimension",
            "allocatable",
            "allocate",
            "deallocate",
            "if",
            "then",
            "else",
            "elseif",
            "endif",
            "do",
            "while",
            "enddo",
            "select",
            "case",
            "default",
            "call",
            "return",
            "contains",
            "interface",
            "type",
            "class",
            "extends",
            "abstract",
            "procedure",
            "pointer",
            "target",
            "intent",
            "in",
            "out",
            "inout",
            "optional",
            "save",
            "data",
            "common",
            "equivalence",
            "goto",
            "continue",
            "stop",
            "pause",
            "print",
            "read",
            "write",
            "open",
            "close",
            "format",
        ),
        typeNames = setOf(),
        builtins = setOf(
            "size",
            "shape",
            "trim",
            "len",
            "adjustl",
            "int",
            "dble",
        ),
        operators = listOf(
            "==",
            "/=",
            "<=",
            ">=",
            "**",
            "=>",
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
            "!",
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
        caseSensitive = false,
    ),
    structure = StructureSpec(
        blockStyle = BlockStyle.END_KEYWORD,
        declarations = listOf(
            DeclarationPattern(
                kind = SymbolKind.MODULE,
                regex = "\\bmodule\\s+([A-Za-z_][A-Za-z0-9_]*)",
                nameGroup = 1,
                description = "Fortran module declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.FUNCTION,
                regex = "\\bfunction\\s+([A-Za-z_][A-Za-z0-9_]*)",
                nameGroup = 1,
                description = "Fortran function declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.VARIABLE,
                regex = "\\bmessage\\s+([A-Za-z_][A-Za-z0-9_]*)",
                nameGroup = 1,
                description = "Fortran variable declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.CONSTANT,
                regex = "\\b([A-Z][A-Z0-9_]{2,})\\s*=",
                nameGroup = 1,
                description = "Fortran constant assignment",
            ),
            DeclarationPattern(
                kind = SymbolKind.MODULE,
                regex = "^\\s*(?:import|use|require|include|using)\\s+([A-Za-z_][A-Za-z0-9_.]*)",
                nameGroup = 1,
                description = "Fortran import",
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
                title = "Fortran function",
                body = listOf(
                    "function \u00241",
                    "  \u00240",
                    "end",
                ),
                description = "Define a Fortran function",
            ),
            SnippetSpec(
                trigger = "if",
                title = "Fortran conditional",
                body = listOf(
                    "if \u00241",
                    "  \u00242",
                    "else",
                    "  \u00240",
                    "end",
                ),
                description = "Fortran if/else",
            ),
            SnippetSpec(
                trigger = "for",
                title = "Fortran loop",
                body = listOf(
                    "for \u00241 in \u00242",
                    "  \u00240",
                    "end",
                ),
                description = "Fortran for loop",
            ),
            SnippetSpec(
                trigger = "class",
                title = "Fortran class",
                body = listOf(
                    "module \u00241",
                    "  \u00240",
                    "end",
                ),
                description = "Define a Fortran class",
            ),
        ),
        diagnosticRules = listOf(
            LanguageDiagnosticRule(
                id = "fortran-debug-output",
                regex = "\\bprint\\b",
                message = "Debug output via print should not ship in Fortran",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "fortran-forbidden",
                regex = "goto",
                message = "'goto' is discouraged in Fortran",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "fortran-goto",
                regex = "\\bgoto\\b",
                message = "goto obscures control flow",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "fortran-type-name-case",
                regex = "\\bmodule\\s+[a-z]",
                message = "Fortran type names should start with an uppercase letter",
                severity = Severity.HINT,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "fortran-todo-marker",
                regex = "\\bTODO\\b",
                message = "Unresolved TODO in Fortran source",
                severity = Severity.INFO,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "fortran-long-identifier",
                regex = "\\b[A-Za-z_][A-Za-z0-9_]{40,}\\b",
                message = "Identifier longer than 40 characters in Fortran",
                severity = Severity.HINT,
                negated = false,
            ),
        ),
        sampleLines = listOf(
            "module greeter",
            "  implicit none",
            "contains",
            "  function greet() result(message)",
            "    character(len=5) :: message",
            "    message = \"Hello\"",
            "  end function greet",
            "end module greeter",
        ),
        debugPrintToken = "print",
        forbiddenTokens = listOf(
            "goto",
        ),
    ),
)

/** Grammar sketch for Fortran: declarations, statements and expressions. */
public fun fortranGrammar(): Grammar = grammar("fortran", "Program") {
    rule("Program") {
        alt("Declaration", "Program")
        epsilon()
    }
    rule("Declaration") {
        alt("'module'", "Identifier", "Block")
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

/** Ada language definition for the expansion parser catalog. */
public val adaSpec: LanguageSpec = LanguageSpec(
    identity = LanguageIdentity(
        id = "ada",
        displayName = "Ada",
        extensions = listOf(
            "adb",
            "ads",
        ),
        fileNames = listOf(),
        mimeTypes = listOf(
            "text/x-ada",
        ),
        aliases = listOf(
            "ada",
        ),
    ),
    lexical = LexicalSpec(
        keywords = setOf(
            "abort",
            "abs",
            "abstract",
            "accept",
            "access",
            "aliased",
            "all",
            "and",
            "array",
            "at",
            "begin",
            "body",
            "case",
            "constant",
            "declare",
            "delay",
            "delta",
            "digits",
            "do",
            "else",
            "elsif",
            "end",
            "entry",
            "exception",
            "exit",
            "for",
            "function",
            "generic",
            "goto",
            "if",
            "in",
            "interface",
            "is",
            "limited",
            "loop",
            "mod",
            "new",
            "not",
            "null",
            "of",
            "or",
            "others",
            "out",
            "overriding",
            "package",
            "parallel",
            "pragma",
            "private",
            "procedure",
            "protected",
            "raise",
            "range",
            "record",
            "rem",
            "renames",
            "requeue",
            "return",
            "reverse",
            "select",
            "separate",
            "some",
            "subtype",
            "synchronized",
            "tagged",
            "task",
            "terminate",
            "then",
            "type",
            "until",
            "use",
            "when",
            "while",
            "with",
            "xor",
        ),
        typeNames = setOf(
            "Integer",
            "Natural",
            "Positive",
            "Float",
            "Boolean",
            "Character",
            "String",
            "Duration",
        ),
        builtins = setOf(
            "Put_Line",
            "Put",
            "Get_Line",
            "Length",
            "Image",
            "Value",
        ),
        operators = listOf(
            ":=",
            "<=",
            ">=",
            "/=",
            "**",
            "=>",
            "..",
            "=",
            "<",
            ">",
            "+",
            "-",
            "*",
            "/",
            "%",
            "&",
        ),
        lineComments = listOf(
            "--",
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
        caseSensitive = false,
    ),
    structure = StructureSpec(
        blockStyle = BlockStyle.END_KEYWORD,
        declarations = listOf(
            DeclarationPattern(
                kind = SymbolKind.MODULE,
                regex = "\\bpackage\\s+([A-Za-z_][A-Za-z0-9_]*)",
                nameGroup = 1,
                description = "Ada package declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.FUNCTION,
                regex = "\\bfunction\\s+([A-Za-z_][A-Za-z0-9_]*)",
                nameGroup = 1,
                description = "Ada function declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.VARIABLE,
                regex = "\\bString\\s+([a-z_][A-Za-z0-9_]*)\\s*[=;:]",
                nameGroup = 1,
                description = "Ada variable declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.CONSTANT,
                regex = "\\b([A-Z][A-Z0-9_]{2,})\\s*=",
                nameGroup = 1,
                description = "Ada constant assignment",
            ),
            DeclarationPattern(
                kind = SymbolKind.MODULE,
                regex = "^\\s*(?:import|use|require|include|using)\\s+([A-Za-z_][A-Za-z0-9_.]*)",
                nameGroup = 1,
                description = "Ada import",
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
                title = "Ada function",
                body = listOf(
                    "function \u00241",
                    "  \u00240",
                    "end",
                ),
                description = "Define a Ada function",
            ),
            SnippetSpec(
                trigger = "if",
                title = "Ada conditional",
                body = listOf(
                    "if \u00241",
                    "  \u00242",
                    "else",
                    "  \u00240",
                    "end",
                ),
                description = "Ada if/else",
            ),
            SnippetSpec(
                trigger = "for",
                title = "Ada loop",
                body = listOf(
                    "for \u00241 in \u00242",
                    "  \u00240",
                    "end",
                ),
                description = "Ada for loop",
            ),
            SnippetSpec(
                trigger = "class",
                title = "Ada class",
                body = listOf(
                    "package \u00241",
                    "  \u00240",
                    "end",
                ),
                description = "Define a Ada class",
            ),
        ),
        diagnosticRules = listOf(
            LanguageDiagnosticRule(
                id = "ada-debug-output",
                regex = "\\bPut_Line\\b",
                message = "Debug output via Put_Line should not ship in Ada",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "ada-forbidden",
                regex = "goto",
                message = "'goto' is discouraged in Ada",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "ada-goto",
                regex = "\\bgoto\\b",
                message = "goto obscures control flow",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "ada-type-name-case",
                regex = "\\bpackage\\s+[a-z]",
                message = "Ada type names should start with an uppercase letter",
                severity = Severity.HINT,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "ada-todo-marker",
                regex = "\\bTODO\\b",
                message = "Unresolved TODO in Ada source",
                severity = Severity.INFO,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "ada-long-identifier",
                regex = "\\b[A-Za-z_][A-Za-z0-9_]{40,}\\b",
                message = "Identifier longer than 40 characters in Ada",
                severity = Severity.HINT,
                negated = false,
            ),
        ),
        sampleLines = listOf(
            "package Greeter is",
            "   function Greet return String;",
            "end Greeter;",
            "package body Greeter is",
            "   function Greet return String is",
            "   begin",
            "      return \"Hello\";",
            "   end Greet;",
            "end Greeter;",
        ),
        debugPrintToken = "Put_Line",
        forbiddenTokens = listOf(
            "goto",
        ),
    ),
)

/** Grammar sketch for Ada: declarations, statements and expressions. */
public fun adaGrammar(): Grammar = grammar("ada", "Program") {
    rule("Program") {
        alt("Declaration", "Program")
        epsilon()
    }
    rule("Declaration") {
        alt("'package'", "Identifier", "Block")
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

/** Zig language definition for the expansion parser catalog. */
public val zigSpec: LanguageSpec = LanguageSpec(
    identity = LanguageIdentity(
        id = "zig",
        displayName = "Zig",
        extensions = listOf(
            "zig",
        ),
        fileNames = listOf(),
        mimeTypes = listOf(
            "text/x-zig",
        ),
        aliases = listOf(
            "zig",
        ),
    ),
    lexical = LexicalSpec(
        keywords = setOf(
            "addrspace",
            "align",
            "allowzero",
            "and",
            "anyframe",
            "anytype",
            "asm",
            "async",
            "await",
            "break",
            "callconv",
            "catch",
            "comptime",
            "const",
            "continue",
            "defer",
            "else",
            "enum",
            "errdefer",
            "error",
            "export",
            "extern",
            "false",
            "fn",
            "for",
            "if",
            "inline",
            "linksection",
            "noalias",
            "noinline",
            "nosuspend",
            "null",
            "opaque",
            "or",
            "orelse",
            "packed",
            "pub",
            "resume",
            "return",
            "linksection",
            "struct",
            "suspend",
            "switch",
            "test",
            "threadlocal",
            "true",
            "try",
            "type",
            "undefined",
            "union",
            "unreachable",
            "usingnamespace",
            "var",
            "volatile",
            "while",
        ),
        typeNames = setOf(
            "i8",
            "i16",
            "i32",
            "i64",
            "i128",
            "isize",
            "u8",
            "u16",
            "u32",
            "u64",
            "u128",
            "usize",
            "f16",
            "f32",
            "f64",
            "bool",
            "void",
            "noreturn",
        ),
        builtins = setOf(
            "print",
            "panic",
            "assert",
            "len",
            "cast",
            "intCast",
            "floatCast",
            "ptrCast",
            "alignCast",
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
                regex = "\\bstruct\\s+([A-Za-z_][A-Za-z0-9_]*)",
                nameGroup = 1,
                description = "Zig struct declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.FUNCTION,
                regex = "\\bfn\\s+([A-Za-z_][A-Za-z0-9_]*)",
                nameGroup = 1,
                description = "Zig function declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.VARIABLE,
                regex = "\\bconst\\s+([A-Za-z_][A-Za-z0-9_]*)",
                nameGroup = 1,
                description = "Zig variable declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.CONSTANT,
                regex = "\\b([A-Z][A-Z0-9_]{2,})\\s*=",
                nameGroup = 1,
                description = "Zig constant assignment",
            ),
            DeclarationPattern(
                kind = SymbolKind.MODULE,
                regex = "^\\s*(?:import|use|require|include|using)\\s+([A-Za-z_][A-Za-z0-9_.]*)",
                nameGroup = 1,
                description = "Zig import",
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
                title = "Zig function",
                body = listOf(
                    "fn \u00241(\u00242) {",
                    "    \u00240",
                    "}",
                ),
                description = "Define a Zig function",
            ),
            SnippetSpec(
                trigger = "if",
                title = "Zig conditional",
                body = listOf(
                    "if (\u00241) {",
                    "    \u00242",
                    "} else {",
                    "    \u00240",
                    "}",
                ),
                description = "Zig if/else",
            ),
            SnippetSpec(
                trigger = "for",
                title = "Zig loop",
                body = listOf(
                    "for (\u00241) {",
                    "    \u00240",
                    "}",
                ),
                description = "Zig for loop",
            ),
            SnippetSpec(
                trigger = "class",
                title = "Zig class",
                body = listOf(
                    "struct \u00241 {",
                    "    \u00240",
                    "}",
                ),
                description = "Define a Zig class",
            ),
        ),
        diagnosticRules = listOf(
            LanguageDiagnosticRule(
                id = "zig-debug-output",
                regex = "\\bprint\\b",
                message = "Debug output via print should not ship in Zig",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "zig-forbidden",
                regex = "undefined",
                message = "'undefined' is discouraged in Zig",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "zig-undefined",
                regex = "\\bundefined\\b",
                message = "undefined values must never be read",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "zig-type-name-case",
                regex = "\\bstruct\\s+[a-z]",
                message = "Zig type names should start with an uppercase letter",
                severity = Severity.HINT,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "zig-empty-block",
                regex = "\\{\\s*\\}",
                message = "Empty block in Zig; add a comment or remove it",
                severity = Severity.HINT,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "zig-long-identifier",
                regex = "\\b[A-Za-z_][A-Za-z0-9_]{40,}\\b",
                message = "Identifier longer than 40 characters in Zig",
                severity = Severity.HINT,
                negated = false,
            ),
        ),
        sampleLines = listOf(
            "const std = @import(\"std\");",
            "pub fn greet() []const u8 {",
            "    const message = \"Hello\";",
            "    return message;",
            "}",
        ),
        debugPrintToken = "print",
        forbiddenTokens = listOf(
            "undefined",
        ),
    ),
)

/** Grammar sketch for Zig: declarations, statements and expressions. */
public fun zigGrammar(): Grammar = grammar("zig", "Program") {
    rule("Program") {
        alt("Declaration", "Program")
        epsilon()
    }
    rule("Declaration") {
        alt("'struct'", "Identifier", "Block")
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

/** Nim language definition for the expansion parser catalog. */
public val nimSpec: LanguageSpec = LanguageSpec(
    identity = LanguageIdentity(
        id = "nim",
        displayName = "Nim",
        extensions = listOf(
            "nim",
            "nims",
            "nimble",
        ),
        fileNames = listOf(),
        mimeTypes = listOf(
            "text/x-nim",
        ),
        aliases = listOf(
            "nim",
        ),
    ),
    lexical = LexicalSpec(
        keywords = setOf(
            "addr",
            "and",
            "as",
            "asm",
            "atomic",
            "bind",
            "block",
            "break",
            "case",
            "cast",
            "concept",
            "const",
            "continue",
            "converter",
            "defer",
            "discard",
            "distinct",
            "div",
            "do",
            "elif",
            "else",
            "end",
            "enum",
            "except",
            "export",
            "finally",
            "for",
            "from",
            "func",
            "generic",
            "if",
            "import",
            "in",
            "include",
            "interface",
            "is",
            "isnot",
            "iterator",
            "let",
            "macro",
            "method",
            "mixin",
            "mod",
            "nil",
            "not",
            "notin",
            "object",
            "of",
            "or",
            "out",
            "proc",
            "ptr",
            "raise",
            "ref",
            "result",
            "return",
            "shl",
            "shr",
            "static",
            "struct",
            "subtype",
            "template",
            "try",
            "tuple",
            "type",
            "using",
            "var",
            "when",
            "while",
            "xor",
            "yield",
        ),
        typeNames = setOf(
            "int",
            "int8",
            "int16",
            "int32",
            "int64",
            "uint",
            "float",
            "float64",
            "bool",
            "char",
            "string",
            "seq",
            "array",
            "Table",
            "HashSet",
        ),
        builtins = setOf(
            "echo",
            "len",
            "add",
            "insert",
            "delete",
            "contains",
            "map",
            "filter",
            "foldl",
            "parseInt",
            "format",
        ),
        operators = listOf(
            "==",
            "!=",
            "<=",
            ">=",
            "..",
            "..<",
            "=",
            "<",
            ">",
            "+",
            "-",
            "*",
            "/",
            "%",
            "&",
            "|",
            "^",
            "~",
            "@",
            "\u0024",
        ),
        lineComments = listOf(
            "#",
        ),
        blockComments = listOf(
            BlockCommentSpec(
                start = "#[",
                end = "]#",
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
                description = "Nim type declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.FUNCTION,
                regex = "\\bproc\\s+([A-Za-z_][A-Za-z0-9_]*)",
                nameGroup = 1,
                description = "Nim function declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.VARIABLE,
                regex = "\\blet\\s+([A-Za-z_][A-Za-z0-9_]*)",
                nameGroup = 1,
                description = "Nim variable declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.CONSTANT,
                regex = "\\b([A-Z][A-Z0-9_]{2,})\\s*=",
                nameGroup = 1,
                description = "Nim constant assignment",
            ),
            DeclarationPattern(
                kind = SymbolKind.MODULE,
                regex = "^\\s*(?:import|use|require|include|using)\\s+([A-Za-z_][A-Za-z0-9_.]*)",
                nameGroup = 1,
                description = "Nim import",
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
                title = "Nim function",
                body = listOf(
                    "proc \u00241(\u00242):",
                    "    \u00240",
                ),
                description = "Define a Nim function",
            ),
            SnippetSpec(
                trigger = "if",
                title = "Nim conditional",
                body = listOf(
                    "if \u00241:",
                    "    \u00242",
                    "else:",
                    "    \u00240",
                ),
                description = "Nim if/else",
            ),
            SnippetSpec(
                trigger = "for",
                title = "Nim loop",
                body = listOf(
                    "for \u00241 in \u00242:",
                    "    \u00240",
                ),
                description = "Nim for loop",
            ),
            SnippetSpec(
                trigger = "class",
                title = "Nim class",
                body = listOf(
                    "type \u00241:",
                    "    \u00240",
                ),
                description = "Define a Nim class",
            ),
        ),
        diagnosticRules = listOf(
            LanguageDiagnosticRule(
                id = "nim-debug-output",
                regex = "\\becho\\b",
                message = "Debug output via echo should not ship in Nim",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "nim-forbidden",
                regex = "addr",
                message = "'addr' is discouraged in Nim",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "nim-addr",
                regex = "\\baddr\\b",
                message = "addr escapes memory safety checks",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "nim-type-name-case",
                regex = "\\btype\\s+[a-z]",
                message = "Nim type names should start with an uppercase letter",
                severity = Severity.HINT,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "nim-pass-only",
                regex = "^\\s*pass\\s*\u0024",
                message = "pass-only body in Nim is probably unfinished",
                severity = Severity.HINT,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "nim-long-identifier",
                regex = "\\b[A-Za-z_][A-Za-z0-9_]{40,}\\b",
                message = "Identifier longer than 40 characters in Nim",
                severity = Severity.HINT,
                negated = false,
            ),
        ),
        sampleLines = listOf(
            "type Greeter = object",
            "  name: string",
            "proc greet(g: Greeter): string =",
            "  let message = \"Hello\"",
            "  message & g.name",
        ),
        debugPrintToken = "echo",
        forbiddenTokens = listOf(
            "addr",
        ),
    ),
)

/** Grammar sketch for Nim: declarations, statements and expressions. */
public fun nimGrammar(): Grammar = grammar("nim", "Program") {
    rule("Program") {
        alt("Declaration", "Program")
        epsilon()
    }
    rule("Declaration") {
        alt("'type'", "Identifier", "Block")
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
