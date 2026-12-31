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

/** Rust language definition for the expansion parser catalog. */
public val rustSpec: LanguageSpec = LanguageSpec(
    identity = LanguageIdentity(
        id = "rust",
        displayName = "Rust",
        extensions = listOf(
            "rs",
        ),
        fileNames = listOf(),
        mimeTypes = listOf(
            "text/x-rust",
        ),
        aliases = listOf(
            "rust",
        ),
    ),
    lexical = LexicalSpec(
        keywords = setOf(
            "as",
            "break",
            "const",
            "continue",
            "crate",
            "else",
            "enum",
            "extern",
            "false",
            "fn",
            "for",
            "if",
            "impl",
            "in",
            "let",
            "loop",
            "match",
            "mod",
            "move",
            "mut",
            "pub",
            "ref",
            "return",
            "self",
            "Self",
            "static",
            "struct",
            "super",
            "trait",
            "true",
            "type",
            "unsafe",
            "use",
            "where",
            "while",
            "async",
            "await",
            "dyn",
            "box",
            "abstract",
            "become",
            "do",
            "final",
            "macro",
            "override",
            "priv",
            "typeof",
            "unsized",
            "virtual",
            "yield",
            "try",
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
            "f32",
            "f64",
            "bool",
            "char",
            "str",
            "String",
            "Vec",
            "Option",
            "Result",
            "Box",
            "Rc",
            "Arc",
            "HashMap",
        ),
        builtins = setOf(
            "println",
            "print",
            "format",
            "vec",
            "panic",
            "assert",
            "assert_eq",
            "matches",
            "todo",
            "unimplemented",
            "dbg",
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
        ),
        strings = listOf(
            StringSpec(
                quote = "\"",
                multiline = false,
                escapes = true,
                prefixes = listOf(
                    "r#",
                    "r",
                    "b",
                ),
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
                description = "Rust struct declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.FUNCTION,
                regex = "\\bfn\\s+([A-Za-z_][A-Za-z0-9_]*)",
                nameGroup = 1,
                description = "Rust function declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.VARIABLE,
                regex = "\\blet\\s+([A-Za-z_][A-Za-z0-9_]*)",
                nameGroup = 1,
                description = "Rust variable declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.CONSTANT,
                regex = "\\b([A-Z][A-Z0-9_]{2,})\\s*=",
                nameGroup = 1,
                description = "Rust constant assignment",
            ),
            DeclarationPattern(
                kind = SymbolKind.MODULE,
                regex = "^\\s*(?:import|use|require|include|using)\\s+([A-Za-z_][A-Za-z0-9_.]*)",
                nameGroup = 1,
                description = "Rust import",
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
        annotationPrefix = "#",
        preprocessorPrefix = null,
    ),
    assistance = AssistanceSpec(
        snippets = listOf(
            SnippetSpec(
                trigger = "fn",
                title = "Rust function",
                body = listOf(
                    "fn \u00241(\u00242) {",
                    "    \u00240",
                    "}",
                ),
                description = "Define a Rust function",
            ),
            SnippetSpec(
                trigger = "if",
                title = "Rust conditional",
                body = listOf(
                    "if (\u00241) {",
                    "    \u00242",
                    "} else {",
                    "    \u00240",
                    "}",
                ),
                description = "Rust if/else",
            ),
            SnippetSpec(
                trigger = "for",
                title = "Rust loop",
                body = listOf(
                    "for (\u00241) {",
                    "    \u00240",
                    "}",
                ),
                description = "Rust for loop",
            ),
            SnippetSpec(
                trigger = "class",
                title = "Rust class",
                body = listOf(
                    "struct \u00241 {",
                    "    \u00240",
                    "}",
                ),
                description = "Define a Rust class",
            ),
        ),
        diagnosticRules = listOf(
            LanguageDiagnosticRule(
                id = "rust-debug-output",
                regex = "\\bprintln\\b",
                message = "Debug output via println should not ship in Rust",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "rust-forbidden",
                regex = "unsafe",
                message = "'unsafe' is discouraged in Rust",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "rust-unwrap",
                regex = "\\.unwrap\\s*\\(",
                message = "unwrap can panic; handle the error",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "rust-type-name-case",
                regex = "\\bstruct\\s+[a-z]",
                message = "Rust type names should start with an uppercase letter",
                severity = Severity.HINT,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "rust-empty-block",
                regex = "\\{\\s*\\}",
                message = "Empty block in Rust; add a comment or remove it",
                severity = Severity.HINT,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "rust-long-identifier",
                regex = "\\b[A-Za-z_][A-Za-z0-9_]{40,}\\b",
                message = "Identifier longer than 40 characters in Rust",
                severity = Severity.HINT,
                negated = false,
            ),
        ),
        sampleLines = listOf(
            "pub struct Greeter {",
            "    name: String,",
            "}",
            "impl Greeter {",
            "    pub fn greet(&self) -> String {",
            "        format!(\"Hello {}\", self.name)",
            "    }",
            "}",
        ),
        debugPrintToken = "println",
        forbiddenTokens = listOf(
            "unsafe",
        ),
    ),
)

/** Grammar sketch for Rust: declarations, statements and expressions. */
public fun rustGrammar(): Grammar = grammar("rust", "Program") {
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

/** Swift language definition for the expansion parser catalog. */
public val swiftSpec: LanguageSpec = LanguageSpec(
    identity = LanguageIdentity(
        id = "swift",
        displayName = "Swift",
        extensions = listOf(
            "swift",
        ),
        fileNames = listOf(),
        mimeTypes = listOf(
            "text/x-swift",
        ),
        aliases = listOf(
            "swift",
        ),
    ),
    lexical = LexicalSpec(
        keywords = setOf(
            "class",
            "struct",
            "enum",
            "protocol",
            "extension",
            "func",
            "var",
            "let",
            "if",
            "else",
            "for",
            "while",
            "repeat",
            "switch",
            "case",
            "default",
            "break",
            "continue",
            "return",
            "guard",
            "defer",
            "do",
            "try",
            "catch",
            "throw",
            "throws",
            "rethrows",
            "import",
            "public",
            "private",
            "fileprivate",
            "internal",
            "open",
            "final",
            "override",
            "static",
            "weak",
            "lazy",
            "mutating",
            "nonmutating",
            "convenience",
            "required",
            "init",
            "deinit",
            "subscript",
            "typealias",
            "associatedtype",
            "where",
            "in",
            "as",
            "is",
            "self",
            "Self",
            "super",
            "nil",
            "true",
            "false",
            "async",
            "await",
            "actor",
            "some",
            "any",
        ),
        typeNames = setOf(
            "Int",
            "Double",
            "Float",
            "Bool",
            "String",
            "Character",
            "Array",
            "Dictionary",
            "Set",
            "Optional",
            "Result",
            "Date",
            "URL",
            "Data",
        ),
        builtins = setOf(
            "print",
            "debugPrint",
            "assert",
            "precondition",
            "fatalError",
            "map",
            "filter",
            "reduce",
            "sorted",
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
                description = "Swift struct declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.FUNCTION,
                regex = "\\bfunc\\s+([A-Za-z_][A-Za-z0-9_]*)",
                nameGroup = 1,
                description = "Swift function declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.VARIABLE,
                regex = "\\blet\\s+([A-Za-z_][A-Za-z0-9_]*)",
                nameGroup = 1,
                description = "Swift variable declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.CONSTANT,
                regex = "\\b([A-Z][A-Z0-9_]{2,})\\s*=",
                nameGroup = 1,
                description = "Swift constant assignment",
            ),
            DeclarationPattern(
                kind = SymbolKind.MODULE,
                regex = "^\\s*(?:import|use|require|include|using)\\s+([A-Za-z_][A-Za-z0-9_.]*)",
                nameGroup = 1,
                description = "Swift import",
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
        annotationPrefix = "@",
        preprocessorPrefix = null,
    ),
    assistance = AssistanceSpec(
        snippets = listOf(
            SnippetSpec(
                trigger = "fn",
                title = "Swift function",
                body = listOf(
                    "func \u00241(\u00242) {",
                    "    \u00240",
                    "}",
                ),
                description = "Define a Swift function",
            ),
            SnippetSpec(
                trigger = "if",
                title = "Swift conditional",
                body = listOf(
                    "if (\u00241) {",
                    "    \u00242",
                    "} else {",
                    "    \u00240",
                    "}",
                ),
                description = "Swift if/else",
            ),
            SnippetSpec(
                trigger = "for",
                title = "Swift loop",
                body = listOf(
                    "for (\u00241) {",
                    "    \u00240",
                    "}",
                ),
                description = "Swift for loop",
            ),
            SnippetSpec(
                trigger = "class",
                title = "Swift class",
                body = listOf(
                    "struct \u00241 {",
                    "    \u00240",
                    "}",
                ),
                description = "Define a Swift class",
            ),
        ),
        diagnosticRules = listOf(
            LanguageDiagnosticRule(
                id = "swift-debug-output",
                regex = "\\bprint\\b",
                message = "Debug output via print should not ship in Swift",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "swift-forbidden",
                regex = "fatalError",
                message = "'fatalError' is discouraged in Swift",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "swift-force-unwrap",
                regex = "\\w+!",
                message = "Force unwrap can crash; use optional binding",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "swift-type-name-case",
                regex = "\\bstruct\\s+[a-z]",
                message = "Swift type names should start with an uppercase letter",
                severity = Severity.HINT,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "swift-empty-block",
                regex = "\\{\\s*\\}",
                message = "Empty block in Swift; add a comment or remove it",
                severity = Severity.HINT,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "swift-long-identifier",
                regex = "\\b[A-Za-z_][A-Za-z0-9_]{40,}\\b",
                message = "Identifier longer than 40 characters in Swift",
                severity = Severity.HINT,
                negated = false,
            ),
        ),
        sampleLines = listOf(
            "import Foundation",
            "struct Greeter {",
            "    let name: String",
            "    func greet() -> String {",
            "        return \"Hello \" + name",
            "    }",
            "}",
        ),
        debugPrintToken = "print",
        forbiddenTokens = listOf(
            "fatalError",
        ),
    ),
)

/** Grammar sketch for Swift: declarations, statements and expressions. */
public fun swiftGrammar(): Grammar = grammar("swift", "Program") {
    rule("Program") {
        alt("Declaration", "Program")
        epsilon()
    }
    rule("Declaration") {
        alt("'struct'", "Identifier", "Block")
        alt("'func'", "Identifier", "Group", "Block")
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

/** Objective-C language definition for the expansion parser catalog. */
public val objectivecSpec: LanguageSpec = LanguageSpec(
    identity = LanguageIdentity(
        id = "objectivec",
        displayName = "Objective-C",
        extensions = listOf(
            "m",
            "mm",
        ),
        fileNames = listOf(),
        mimeTypes = listOf(
            "text/x-objectivec",
        ),
        aliases = listOf(
            "objectivec",
        ),
    ),
    lexical = LexicalSpec(
        keywords = setOf(
            "interface",
            "implementation",
            "protocol",
            "end",
            "class",
            "category",
            "property",
            "synthesize",
            "dynamic",
            "if",
            "else",
            "for",
            "while",
            "do",
            "switch",
            "case",
            "break",
            "continue",
            "return",
            "self",
            "super",
            "nil",
            "YES",
            "NO",
            "id",
            "SEL",
            "IMP",
            "BOOL",
            "int",
            "long",
            "double",
            "float",
            "char",
            "void",
            "static",
            "const",
            "extern",
            "enum",
            "struct",
            "union",
            "typedef",
            "sizeof",
        ),
        typeNames = setOf(
            "NSString",
            "NSArray",
            "NSDictionary",
            "NSMutableArray",
            "NSNumber",
            "NSObject",
            "NSInteger",
            "NSUInteger",
            "CGFloat",
        ),
        builtins = setOf(
            "NSLog",
            "NSStringFromClass",
            "alloc",
            "init",
            "retain",
            "release",
            "autorelease",
            "copy",
            "mutableCopy",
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
            "&=",
            "|=",
            "^=",
            "<<=",
            ">>=",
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
                regex = "^@interface\\s+([A-Za-z_][A-Za-z0-9_]*)",
                nameGroup = 1,
                description = "Objective-C type declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.METHOD,
                regex = "^-\\s*\\([^)]*\\)\\s*([A-Za-z_][A-Za-z0-9_]*)",
                nameGroup = 1,
                description = "Objective-C method declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.VARIABLE,
                regex = "\\bNSString\\s+([a-z_][A-Za-z0-9_]*)\\s*[=;:]",
                nameGroup = 1,
                description = "Objective-C variable declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.CONSTANT,
                regex = "\\b([A-Z][A-Z0-9_]{2,})\\s*=",
                nameGroup = 1,
                description = "Objective-C constant assignment",
            ),
            DeclarationPattern(
                kind = SymbolKind.MODULE,
                regex = "^\\s*(?:import|use|require|include|using)\\s+([A-Za-z_][A-Za-z0-9_.]*)",
                nameGroup = 1,
                description = "Objective-C import",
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
        preprocessorPrefix = "#",
    ),
    assistance = AssistanceSpec(
        snippets = listOf(
            SnippetSpec(
                trigger = "fn",
                title = "Objective-C function",
                body = listOf(
                    "- \u00241(\u00242) {",
                    "    \u00240",
                    "}",
                ),
                description = "Define a Objective-C function",
            ),
            SnippetSpec(
                trigger = "if",
                title = "Objective-C conditional",
                body = listOf(
                    "if (\u00241) {",
                    "    \u00242",
                    "} else {",
                    "    \u00240",
                    "}",
                ),
                description = "Objective-C if/else",
            ),
            SnippetSpec(
                trigger = "for",
                title = "Objective-C loop",
                body = listOf(
                    "for (\u00241) {",
                    "    \u00240",
                    "}",
                ),
                description = "Objective-C for loop",
            ),
            SnippetSpec(
                trigger = "class",
                title = "Objective-C class",
                body = listOf(
                    "@interface \u00241 {",
                    "    \u00240",
                    "}",
                ),
                description = "Define a Objective-C class",
            ),
        ),
        diagnosticRules = listOf(
            LanguageDiagnosticRule(
                id = "objectivec-debug-output",
                regex = "\\bNSLog\\b",
                message = "Debug output via NSLog should not ship in Objective-C",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "objectivec-forbidden",
                regex = "goto",
                message = "'goto' is discouraged in Objective-C",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "objc-manual-retain",
                regex = "\\bretain\\b",
                message = "Manual retain under ARC is an error",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "objectivec-empty-block",
                regex = "\\{\\s*\\}",
                message = "Empty block in Objective-C; add a comment or remove it",
                severity = Severity.HINT,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "objectivec-long-identifier",
                regex = "\\b[A-Za-z_][A-Za-z0-9_]{40,}\\b",
                message = "Identifier longer than 40 characters in Objective-C",
                severity = Severity.HINT,
                negated = false,
            ),
        ),
        sampleLines = listOf(
            "#import <Foundation/Foundation.h>",
            "@interface Greeter : NSObject",
            "- (NSString *)greet;",
            "@end",
        ),
        debugPrintToken = "NSLog",
        forbiddenTokens = listOf(
            "goto",
        ),
    ),
)

/** Grammar sketch for Objective-C: declarations, statements and expressions. */
public fun objectivecGrammar(): Grammar = grammar("objectivec", "Program") {
    rule("Program") {
        alt("Declaration", "Program")
        epsilon()
    }
    rule("Declaration") {
        alt("'@interface'", "Identifier", "Block")
        alt("'-'", "Identifier", "Group", "Block")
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

/** Python language definition for the expansion parser catalog. */
public val pythonSpec: LanguageSpec = LanguageSpec(
    identity = LanguageIdentity(
        id = "python",
        displayName = "Python",
        extensions = listOf(
            "py",
            "pyi",
        ),
        fileNames = listOf(),
        mimeTypes = listOf(
            "text/x-python",
        ),
        aliases = listOf(
            "python",
        ),
    ),
    lexical = LexicalSpec(
        keywords = setOf(
            "False",
            "None",
            "True",
            "and",
            "as",
            "assert",
            "async",
            "await",
            "break",
            "class",
            "continue",
            "def",
            "del",
            "elif",
            "else",
            "except",
            "finally",
            "for",
            "from",
            "global",
            "if",
            "import",
            "in",
            "is",
            "lambda",
            "nonlocal",
            "not",
            "or",
            "pass",
            "raise",
            "return",
            "try",
            "while",
            "with",
            "yield",
            "match",
            "case",
            "type",
        ),
        typeNames = setOf(
            "int",
            "float",
            "bool",
            "str",
            "bytes",
            "list",
            "dict",
            "set",
            "tuple",
            "frozenset",
            "object",
            "Exception",
            "ValueError",
        ),
        builtins = setOf(
            "print",
            "len",
            "range",
            "enumerate",
            "zip",
            "map",
            "filter",
            "sum",
            "min",
            "max",
            "sorted",
            "isinstance",
            "hasattr",
            "getattr",
            "repr",
        ),
        operators = listOf(
            "==",
            "!=",
            "<=",
            ">=",
            "**",
            "//",
            "+=",
            "-=",
            "*=",
            "/=",
            "%=",
            ":=",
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
                quote = "\"\"\"",
                multiline = true,
                escapes = true,
                prefixes = listOf(),
            ),
            StringSpec(
                quote = "'''",
                multiline = true,
                escapes = true,
                prefixes = listOf(),
            ),
            StringSpec(
                quote = "\"",
                multiline = false,
                escapes = true,
                prefixes = listOf(
                    "f",
                    "r",
                    "b",
                ),
            ),
            StringSpec(
                quote = "'",
                multiline = false,
                escapes = true,
                prefixes = listOf(
                    "f",
                    "r",
                    "b",
                ),
            ),
        ),
        caseSensitive = true,
    ),
    structure = StructureSpec(
        blockStyle = BlockStyle.INDENTATION,
        declarations = listOf(
            DeclarationPattern(
                kind = SymbolKind.CLASS,
                regex = "\\bclass\\s+([A-Za-z_][A-Za-z0-9_]*)",
                nameGroup = 1,
                description = "Python class declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.FUNCTION,
                regex = "\\bdef\\s+([A-Za-z_][A-Za-z0-9_]*)",
                nameGroup = 1,
                description = "Python function declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.VARIABLE,
                regex = "\\bself\\s+([A-Za-z_][A-Za-z0-9_]*)",
                nameGroup = 1,
                description = "Python variable declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.CONSTANT,
                regex = "\\b([A-Z][A-Z0-9_]{2,})\\s*=",
                nameGroup = 1,
                description = "Python constant assignment",
            ),
            DeclarationPattern(
                kind = SymbolKind.MODULE,
                regex = "^\\s*(?:import|use|require|include|using)\\s+([A-Za-z_][A-Za-z0-9_.]*)",
                nameGroup = 1,
                description = "Python import",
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
                title = "Python function",
                body = listOf(
                    "def \u00241(\u00242):",
                    "    \u00240",
                ),
                description = "Define a Python function",
            ),
            SnippetSpec(
                trigger = "if",
                title = "Python conditional",
                body = listOf(
                    "if \u00241:",
                    "    \u00242",
                    "else:",
                    "    \u00240",
                ),
                description = "Python if/else",
            ),
            SnippetSpec(
                trigger = "for",
                title = "Python loop",
                body = listOf(
                    "for \u00241 in \u00242:",
                    "    \u00240",
                ),
                description = "Python for loop",
            ),
            SnippetSpec(
                trigger = "class",
                title = "Python class",
                body = listOf(
                    "class \u00241:",
                    "    \u00240",
                ),
                description = "Define a Python class",
            ),
        ),
        diagnosticRules = listOf(
            LanguageDiagnosticRule(
                id = "python-debug-output",
                regex = "\\bprint\\b",
                message = "Debug output via print should not ship in Python",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "python-forbidden",
                regex = "eval",
                message = "'eval' is discouraged in Python",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "python-bare-except",
                regex = "except\\s*:",
                message = "Bare except hides programming errors",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "python-type-name-case",
                regex = "\\bclass\\s+[a-z]",
                message = "Python type names should start with an uppercase letter",
                severity = Severity.HINT,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "python-pass-only",
                regex = "^\\s*pass\\s*\u0024",
                message = "pass-only body in Python is probably unfinished",
                severity = Severity.HINT,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "python-long-identifier",
                regex = "\\b[A-Za-z_][A-Za-z0-9_]{40,}\\b",
                message = "Identifier longer than 40 characters in Python",
                severity = Severity.HINT,
                negated = false,
            ),
        ),
        sampleLines = listOf(
            "class Greeter:",
            "    def __init__(self, name):",
            "        self.name = name",
            "    def greet(self):",
            "        message = \"Hello\"",
            "        return message + self.name",
        ),
        debugPrintToken = "print",
        forbiddenTokens = listOf(
            "eval",
        ),
    ),
)

/** Grammar sketch for Python: declarations, statements and expressions. */
public fun pythonGrammar(): Grammar = grammar("python", "Program") {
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
