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

/** Assembly language definition for the expansion parser catalog. */
public val assemblySpec: LanguageSpec = LanguageSpec(
    identity = LanguageIdentity(
        id = "assembly",
        displayName = "Assembly",
        extensions = listOf(
            "asm",
            "s",
            "S",
        ),
        fileNames = listOf(),
        mimeTypes = listOf(
            "text/x-assembly",
        ),
        aliases = listOf(
            "assembly",
        ),
    ),
    lexical = LexicalSpec(
        keywords = setOf(
            "mov",
            "push",
            "pop",
            "call",
            "ret",
            "jmp",
            "je",
            "jne",
            "jz",
            "jnz",
            "jl",
            "jle",
            "jg",
            "jge",
            "cmp",
            "test",
            "add",
            "sub",
            "mul",
            "imul",
            "div",
            "idiv",
            "inc",
            "dec",
            "and",
            "or",
            "xor",
            "not",
            "shl",
            "shr",
            "sar",
            "lea",
            "nop",
            "int",
            "syscall",
            "enter",
            "leave",
            "loop",
            "rep",
            "movsb",
            "stosb",
            "lodsb",
            "cmpsb",
            "scasb",
            "section",
            "global",
            "extern",
            "bits",
            "org",
            "db",
            "dw",
            "dd",
            "dq",
            "resb",
            "resw",
            "resd",
        ),
        typeNames = setOf(
            "rax",
            "rbx",
            "rcx",
            "rdx",
            "rsi",
            "rdi",
            "rbp",
            "rsp",
            "r8",
            "r9",
            "r10",
            "r11",
            "r12",
            "r13",
            "r14",
            "r15",
            "eax",
            "ebx",
            "ecx",
            "edx",
            "esi",
            "edi",
            "esp",
            "ebp",
            "ax",
            "bx",
            "cx",
            "dx",
            "al",
            "bl",
            "cl",
            "dl",
        ),
        builtins = setOf(),
        operators = listOf(
            "=",
            "<",
            ">",
            "+",
            "-",
            "*",
            "/",
            "%",
            ",",
            ":",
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
        blockStyle = BlockStyle.NONE,
        declarations = listOf(
            DeclarationPattern(
                kind = SymbolKind.SECTION,
                regex = "^section\\s+\\.(\\w+)",
                nameGroup = 1,
                description = "Assembly section",
            ),
            DeclarationPattern(
                kind = SymbolKind.FUNCTION,
                regex = "^([A-Za-z_]\\w*):",
                nameGroup = 1,
                description = "Assembly label",
            ),
            DeclarationPattern(
                kind = SymbolKind.KEY,
                regex = "^global\\s+(\\w+)",
                nameGroup = 1,
                description = "Assembly exported symbol",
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
                title = "Assembly section",
                body = listOf(
                    "\u00241",
                    "\u00240",
                ),
                description = "Insert a Assembly section",
            ),
            SnippetSpec(
                trigger = "entry",
                title = "Assembly entry",
                body = listOf(
                    "\u00241 = \u00242",
                    "\u00240",
                ),
                description = "Insert a Assembly entry",
            ),
            SnippetSpec(
                trigger = "comment",
                title = "Assembly comment",
                body = listOf(
                    "# \u00241",
                    "\u00240",
                ),
                description = "Insert a Assembly comment",
            ),
            SnippetSpec(
                trigger = "block",
                title = "Assembly block",
                body = listOf(
                    "\u00241 {",
                    "  \u00240",
                    "}",
                ),
                description = "Insert a Assembly block",
            ),
        ),
        diagnosticRules = listOf(
            LanguageDiagnosticRule(
                id = "assembly-debug-output",
                regex = "\\bint\\b",
                message = "Debug output via int should not ship in Assembly",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "assembly-forbidden",
                regex = "int",
                message = "'int' is discouraged in Assembly",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "asm-int80",
                regex = "int\\s+0x80",
                message = "Use syscall instead of int 0x80 on x86-64",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "assembly-todo-marker",
                regex = "\\bTODO\\b",
                message = "Unresolved TODO in Assembly source",
                severity = Severity.INFO,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "assembly-long-identifier",
                regex = "\\b[A-Za-z_][A-Za-z0-9_]{40,}\\b",
                message = "Identifier longer than 40 characters in Assembly",
                severity = Severity.HINT,
                negated = false,
            ),
        ),
        sampleLines = listOf(
            "section .text",
            "global _start",
            "_start:",
            "    mov rax, 60",
            "    xor rdi, rdi",
            "    syscall",
        ),
        debugPrintToken = "int",
        forbiddenTokens = listOf(
            "int",
        ),
    ),
)

/** Grammar sketch for Assembly: declarations, statements and expressions. */
public fun assemblyGrammar(): Grammar = grammar("assembly", "Program") {
    rule("Program") {
        alt("Declaration", "Program")
        epsilon()
    }
    rule("Declaration") {
        alt("'section'", "Identifier", "Block")
        alt("'_start'", "Identifier", "Group", "Block")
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

/** Vimscript language definition for the expansion parser catalog. */
public val vimscriptSpec: LanguageSpec = LanguageSpec(
    identity = LanguageIdentity(
        id = "vimscript",
        displayName = "Vimscript",
        extensions = listOf(
            "vim",
        ),
        fileNames = listOf(),
        mimeTypes = listOf(
            "text/x-vimscript",
        ),
        aliases = listOf(
            "vimscript",
        ),
    ),
    lexical = LexicalSpec(
        keywords = setOf(
            "let",
            "set",
            "setlocal",
            "setglobal",
            "function",
            "endfunction",
            "return",
            "if",
            "elseif",
            "else",
            "endif",
            "for",
            "endfor",
            "while",
            "endwhile",
            "try",
            "catch",
            "finally",
            "endtry",
            "throw",
            "echo",
            "echom",
            "execute",
            "call",
            "silent",
            "normal",
            "nnoremap",
            "inoremap",
            "vnoremap",
            "xnoremap",
            "onoremap",
            "cnoremap",
            "tnoremap",
            "map",
            "nmap",
            "imap",
            "vmap",
            "autocmd",
            "augroup",
            "END",
            "command",
            "highlight",
            "syntax",
            "filetype",
            "plugin",
            "indent",
            "on",
            "off",
        ),
        typeNames = setOf(
            "string",
            "number",
            "float",
            "list",
            "dict",
            "funcref",
            "bool",
        ),
        builtins = setOf(
            "expand",
            "getline",
            "setline",
            "append",
            "len",
            "keys",
            "values",
            "has",
            "exists",
        ),
        operators = listOf(
            "==",
            "!=",
            "<=",
            ">=",
            "=~",
            "!~",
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
            ".",
        ),
        lineComments = listOf(
            "\"",
        ),
        blockComments = listOf(),
        strings = listOf(
            StringSpec(
                quote = "'",
                multiline = false,
                escapes = false,
                prefixes = listOf(),
            ),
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
        blockStyle = BlockStyle.END_KEYWORD,
        declarations = listOf(
            DeclarationPattern(
                kind = SymbolKind.CLASS,
                regex = "\\bfunction\\s+([A-Za-z_][A-Za-z0-9_]*)",
                nameGroup = 1,
                description = "Vimscript class declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.FUNCTION,
                regex = "\\bfunction\\s+([A-Za-z_][A-Za-z0-9_]*)",
                nameGroup = 1,
                description = "Vimscript function declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.VARIABLE,
                regex = "\\blet\\s+([A-Za-z_][A-Za-z0-9_]*)",
                nameGroup = 1,
                description = "Vimscript variable declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.CONSTANT,
                regex = "\\b([A-Z][A-Z0-9_]{2,})\\s*=",
                nameGroup = 1,
                description = "Vimscript constant assignment",
            ),
            DeclarationPattern(
                kind = SymbolKind.MODULE,
                regex = "^\\s*(?:import|use|require|include|using)\\s+([A-Za-z_][A-Za-z0-9_.]*)",
                nameGroup = 1,
                description = "Vimscript import",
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
                title = "Vimscript function",
                body = listOf(
                    "function \u00241",
                    "  \u00240",
                    "end",
                ),
                description = "Define a Vimscript function",
            ),
            SnippetSpec(
                trigger = "if",
                title = "Vimscript conditional",
                body = listOf(
                    "if \u00241",
                    "  \u00242",
                    "else",
                    "  \u00240",
                    "end",
                ),
                description = "Vimscript if/else",
            ),
            SnippetSpec(
                trigger = "for",
                title = "Vimscript loop",
                body = listOf(
                    "for \u00241 in \u00242",
                    "  \u00240",
                    "end",
                ),
                description = "Vimscript for loop",
            ),
            SnippetSpec(
                trigger = "class",
                title = "Vimscript class",
                body = listOf(
                    "function \u00241",
                    "  \u00240",
                    "end",
                ),
                description = "Define a Vimscript class",
            ),
        ),
        diagnosticRules = listOf(
            LanguageDiagnosticRule(
                id = "vimscript-debug-output",
                regex = "\\bechom\\b",
                message = "Debug output via echom should not ship in Vimscript",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "vimscript-forbidden",
                regex = "execute",
                message = "'execute' is discouraged in Vimscript",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "vim-execute",
                regex = "\\bexecute\\b",
                message = "execute with user input is injection-prone",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "vimscript-type-name-case",
                regex = "\\bfunction\\s+[a-z]",
                message = "Vimscript type names should start with an uppercase letter",
                severity = Severity.HINT,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "vimscript-todo-marker",
                regex = "\\bTODO\\b",
                message = "Unresolved TODO in Vimscript source",
                severity = Severity.INFO,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "vimscript-long-identifier",
                regex = "\\b[A-Za-z_][A-Za-z0-9_]{40,}\\b",
                message = "Identifier longer than 40 characters in Vimscript",
                severity = Severity.HINT,
                negated = false,
            ),
        ),
        sampleLines = listOf(
            "function! Greet(name) abort",
            "  let message = 'Hello'",
            "  return message . a:name",
            "endfunction",
        ),
        debugPrintToken = "echom",
        forbiddenTokens = listOf(
            "execute",
        ),
    ),
)

/** Grammar sketch for Vimscript: declarations, statements and expressions. */
public fun vimscriptGrammar(): Grammar = grammar("vimscript", "Program") {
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

/** Common Lisp language definition for the expansion parser catalog. */
public val lispSpec: LanguageSpec = LanguageSpec(
    identity = LanguageIdentity(
        id = "lisp",
        displayName = "Common Lisp",
        extensions = listOf(
            "lisp",
            "cl",
            "el",
        ),
        fileNames = listOf(),
        mimeTypes = listOf(
            "text/x-lisp",
        ),
        aliases = listOf(
            "lisp",
        ),
    ),
    lexical = LexicalSpec(
        keywords = setOf(
            "defun",
            "defvar",
            "defparameter",
            "defconstant",
            "defmacro",
            "defclass",
            "defmethod",
            "defgeneric",
            "let",
            "let*",
            "lambda",
            "if",
            "when",
            "unless",
            "cond",
            "case",
            "ecase",
            "typecase",
            "progn",
            "prog1",
            "prog2",
            "block",
            "return-from",
            "tagbody",
            "go",
            "loop",
            "do",
            "dolist",
            "dotimes",
            "setq",
            "setf",
            "incf",
            "decf",
            "push",
            "pop",
            "quote",
            "function",
            "funcall",
            "apply",
            "values",
            "multiple-value-bind",
            "destructuring-bind",
            "handler-case",
            "restart-case",
            "unwind-protect",
            "declare",
            "declaim",
            "proclaim",
            "in-package",
            "defpackage",
            "export",
            "import",
        ),
        typeNames = setOf(
            "integer",
            "float",
            "ratio",
            "complex",
            "character",
            "string",
            "symbol",
            "list",
            "vector",
            "hash-table",
            "stream",
        ),
        builtins = setOf(
            "print",
            "princ",
            "format",
            "car",
            "cdr",
            "cons",
            "append",
            "mapcar",
            "reduce",
            "length",
            "nth",
            "elt",
            "gethash",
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
        blockComments = listOf(
            BlockCommentSpec(
                start = "#|",
                end = "|#",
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
        ),
        caseSensitive = true,
    ),
    structure = StructureSpec(
        blockStyle = BlockStyle.NONE,
        declarations = listOf(
            DeclarationPattern(
                kind = SymbolKind.CLASS,
                regex = "\\bdefun\\s+([A-Za-z_][A-Za-z0-9_]*)",
                nameGroup = 1,
                description = "Common Lisp defun declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.FUNCTION,
                regex = "\\bdefun\\s+([a-z_][A-Za-z0-9_]*)\\s*\\(",
                nameGroup = 1,
                description = "Common Lisp function declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.VARIABLE,
                regex = "\\blet\\s+([A-Za-z_][A-Za-z0-9_]*)",
                nameGroup = 1,
                description = "Common Lisp variable declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.CONSTANT,
                regex = "\\b([A-Z][A-Z0-9_]{2,})\\s*=",
                nameGroup = 1,
                description = "Common Lisp constant assignment",
            ),
            DeclarationPattern(
                kind = SymbolKind.MODULE,
                regex = "^\\s*(?:import|use|require|include|using)\\s+([A-Za-z_][A-Za-z0-9_.]*)",
                nameGroup = 1,
                description = "Common Lisp import",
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
                title = "Common Lisp section",
                body = listOf(
                    "\u00241",
                    "\u00240",
                ),
                description = "Insert a Common Lisp section",
            ),
            SnippetSpec(
                trigger = "entry",
                title = "Common Lisp entry",
                body = listOf(
                    "\u00241 = \u00242",
                    "\u00240",
                ),
                description = "Insert a Common Lisp entry",
            ),
            SnippetSpec(
                trigger = "comment",
                title = "Common Lisp comment",
                body = listOf(
                    "# \u00241",
                    "\u00240",
                ),
                description = "Insert a Common Lisp comment",
            ),
            SnippetSpec(
                trigger = "block",
                title = "Common Lisp block",
                body = listOf(
                    "\u00241 {",
                    "  \u00240",
                    "}",
                ),
                description = "Insert a Common Lisp block",
            ),
        ),
        diagnosticRules = listOf(
            LanguageDiagnosticRule(
                id = "lisp-debug-output",
                regex = "\\bprint\\b",
                message = "Debug output via print should not ship in Common Lisp",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "lisp-forbidden",
                regex = "eval",
                message = "'eval' is discouraged in Common Lisp",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "lisp-eval",
                regex = "\\(eval\\s",
                message = "eval defeats compilation and analysis",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "lisp-todo-marker",
                regex = "\\bTODO\\b",
                message = "Unresolved TODO in Common Lisp source",
                severity = Severity.INFO,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "lisp-long-identifier",
                regex = "\\b[A-Za-z_][A-Za-z0-9_]{40,}\\b",
                message = "Identifier longer than 40 characters in Common Lisp",
                severity = Severity.HINT,
                negated = false,
            ),
        ),
        sampleLines = listOf(
            "(defun greet (name)",
            "  (let ((message \"Hello\"))",
            "    (concatenate 'string message name)))",
        ),
        debugPrintToken = "print",
        forbiddenTokens = listOf(
            "eval",
        ),
    ),
)

/** Grammar sketch for Common Lisp: declarations, statements and expressions. */
public fun lispGrammar(): Grammar = grammar("lisp", "Program") {
    rule("Program") {
        alt("Declaration", "Program")
        epsilon()
    }
    rule("Declaration") {
        alt("'defun'", "Identifier", "Block")
        alt("'defun'", "Identifier", "Group", "Block")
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

/** Scheme language definition for the expansion parser catalog. */
public val schemeSpec: LanguageSpec = LanguageSpec(
    identity = LanguageIdentity(
        id = "scheme",
        displayName = "Scheme",
        extensions = listOf(
            "scm",
            "ss",
            "rkt",
        ),
        fileNames = listOf(),
        mimeTypes = listOf(
            "text/x-scheme",
        ),
        aliases = listOf(
            "scheme",
        ),
    ),
    lexical = LexicalSpec(
        keywords = setOf(
            "define",
            "define-record-type",
            "lambda",
            "let",
            "let*",
            "letrec",
            "let-values",
            "if",
            "cond",
            "case",
            "and",
            "or",
            "when",
            "unless",
            "begin",
            "do",
            "delay",
            "force",
            "quote",
            "quasiquote",
            "unquote",
            "unquote-splicing",
            "set!",
            "define-syntax",
            "let-syntax",
            "syntax-rules",
            "import",
            "export",
            "library",
        ),
        typeNames = setOf(
            "number",
            "boolean",
            "char",
            "string",
            "symbol",
            "pair",
            "vector",
            "bytevector",
            "procedure",
            "port",
        ),
        builtins = setOf(
            "display",
            "newline",
            "write",
            "read",
            "car",
            "cdr",
            "cons",
            "list",
            "append",
            "map",
            "for-each",
            "length",
            "vector-ref",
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
        blockComments = listOf(
            BlockCommentSpec(
                start = "#|",
                end = "|#",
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
        ),
        caseSensitive = true,
    ),
    structure = StructureSpec(
        blockStyle = BlockStyle.NONE,
        declarations = listOf(
            DeclarationPattern(
                kind = SymbolKind.FUNCTION,
                regex = "\\(define\\s+\\(([A-Za-z_][\\w-]*)",
                nameGroup = 1,
                description = "Scheme procedure",
            ),
            DeclarationPattern(
                kind = SymbolKind.VARIABLE,
                regex = "\\(define\\s+([A-Za-z_]\\w*)",
                nameGroup = 1,
                description = "Scheme definition",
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
                title = "Scheme section",
                body = listOf(
                    "\u00241",
                    "\u00240",
                ),
                description = "Insert a Scheme section",
            ),
            SnippetSpec(
                trigger = "entry",
                title = "Scheme entry",
                body = listOf(
                    "\u00241 = \u00242",
                    "\u00240",
                ),
                description = "Insert a Scheme entry",
            ),
            SnippetSpec(
                trigger = "comment",
                title = "Scheme comment",
                body = listOf(
                    "# \u00241",
                    "\u00240",
                ),
                description = "Insert a Scheme comment",
            ),
            SnippetSpec(
                trigger = "block",
                title = "Scheme block",
                body = listOf(
                    "\u00241 {",
                    "  \u00240",
                    "}",
                ),
                description = "Insert a Scheme block",
            ),
        ),
        diagnosticRules = listOf(
            LanguageDiagnosticRule(
                id = "scheme-debug-output",
                regex = "\\bdisplay\\b",
                message = "Debug output via display should not ship in Scheme",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "scheme-forbidden",
                regex = "eval",
                message = "'eval' is discouraged in Scheme",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "scheme-eval",
                regex = "\\(eval\\s",
                message = "eval defeats static analysis",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "scheme-todo-marker",
                regex = "\\bTODO\\b",
                message = "Unresolved TODO in Scheme source",
                severity = Severity.INFO,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "scheme-long-identifier",
                regex = "\\b[A-Za-z_][A-Za-z0-9_]{40,}\\b",
                message = "Identifier longer than 40 characters in Scheme",
                severity = Severity.HINT,
                negated = false,
            ),
        ),
        sampleLines = listOf(
            "(define (greet name)",
            "  (let ((message \"Hello\"))",
            "    (string-append message name)))",
        ),
        debugPrintToken = "display",
        forbiddenTokens = listOf(
            "eval",
        ),
    ),
)

/** Grammar sketch for Scheme: declarations, statements and expressions. */
public fun schemeGrammar(): Grammar = grammar("scheme", "Program") {
    rule("Program") {
        alt("Declaration", "Program")
        epsilon()
    }
    rule("Declaration") {
        alt("'define'", "Identifier", "Block")
        alt("'define'", "Identifier", "Group", "Block")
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
