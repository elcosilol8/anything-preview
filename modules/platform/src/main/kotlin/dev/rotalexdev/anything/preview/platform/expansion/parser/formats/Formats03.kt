package dev.rotalexdev.anything.preview.platform.expansion.parser.formats

import dev.rotalexdev.anything.preview.platform.Severity
import dev.rotalexdev.anything.preview.platform.expansion.parser.core.AssistanceSpec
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

/** CSV language definition for the expansion parser catalog. */
public val csvSpec: LanguageSpec = LanguageSpec(
    identity = LanguageIdentity(
        id = "csv",
        displayName = "CSV",
        extensions = listOf(
            "csv",
            "tsv",
        ),
        fileNames = listOf(),
        mimeTypes = listOf(
            "text/x-csv",
        ),
        aliases = listOf(
            "csv",
        ),
    ),
    lexical = LexicalSpec(
        keywords = setOf(
            "id",
            "name",
            "email",
            "created_at",
            "updated_at",
            "status",
            "amount",
            "currency",
            "country",
            "city",
        ),
        typeNames = setOf(
            "string",
            "integer",
            "decimal",
            "date",
            "boolean",
        ),
        builtins = setOf(
            "true",
            "false",
            "null",
        ),
        operators = listOf(
            ",",
        ),
        lineComments = listOf(),
        blockComments = listOf(),
        strings = listOf(
            StringSpec(
                quote = "\"",
                multiline = false,
                escapes = false,
                prefixes = listOf(),
            ),
        ),
        caseSensitive = true,
    ),
    structure = StructureSpec(
        blockStyle = BlockStyle.NONE,
        declarations = listOf(
            DeclarationPattern(
                kind = SymbolKind.KEY,
                regex = "^([A-Za-z_][A-Za-z0-9_]*),",
                nameGroup = 1,
                description = "CSV first column header",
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
                trigger = "pair",
                title = "CSV key value",
                body = listOf(
                    "\u00241: \u00242",
                    "\u00240",
                ),
                description = "Insert a CSV entry",
            ),
            SnippetSpec(
                trigger = "section",
                title = "CSV section",
                body = listOf(
                    "[\u00241]",
                    "\u00242 = \u00240",
                ),
                description = "Insert a CSV section",
            ),
            SnippetSpec(
                trigger = "list",
                title = "CSV list",
                body = listOf(
                    "- \u00241",
                    "- \u00242",
                    "\u00240",
                ),
                description = "Insert a CSV list",
            ),
            SnippetSpec(
                trigger = "comment",
                title = "CSV comment",
                body = listOf(
                    "# \u00241",
                    "\u00240",
                ),
                description = "Insert a CSV comment",
            ),
        ),
        diagnosticRules = listOf(
            LanguageDiagnosticRule(
                id = "csv-forbidden",
                regex = ";",
                message = "';' is discouraged in CSV",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "csv-semicolon",
                regex = ";",
                message = "Semicolon delimiter in a comma CSV file",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "csv-todo-marker",
                regex = "\\bTODO\\b",
                message = "Unresolved TODO in CSV source",
                severity = Severity.INFO,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "csv-long-identifier",
                regex = "\\b[A-Za-z_][A-Za-z0-9_]{40,}\\b",
                message = "Identifier longer than 40 characters in CSV",
                severity = Severity.HINT,
                negated = false,
            ),
        ),
        sampleLines = listOf(
            "id,name,email,status",
            "1,Ada,ada@example.com,active",
            "2,Grace,grace@example.com,active",
        ),
        debugPrintToken = null,
        forbiddenTokens = listOf(),
    ),
)

/** Grammar sketch for CSV: declarations, statements and expressions. */
public fun csvGrammar(): Grammar = grammar("csv", "Program") {
    rule("Program") {
        alt("Declaration", "Program")
        epsilon()
    }
    rule("Declaration") {
        alt("','", "Identifier", "Block")
        alt("';'", "Identifier", "Group", "Block")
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
        alt("'{'", "Expression", "Block")
        alt("'}'", "Expression")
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

/** INI language definition for the expansion parser catalog. */
public val iniSpec: LanguageSpec = LanguageSpec(
    identity = LanguageIdentity(
        id = "ini",
        displayName = "INI",
        extensions = listOf(
            "ini",
            "cfg",
            "conf",
        ),
        fileNames = listOf(),
        mimeTypes = listOf(
            "text/x-ini",
        ),
        aliases = listOf(
            "ini",
        ),
    ),
    lexical = LexicalSpec(
        keywords = setOf(
            "true",
            "false",
            "yes",
            "no",
            "on",
            "off",
        ),
        typeNames = setOf(
            "string",
            "integer",
            "float",
            "boolean",
        ),
        builtins = setOf(
            "host",
            "port",
            "user",
            "password",
            "database",
            "timeout",
            "debug",
            "level",
        ),
        operators = listOf(
            "=",
            ":",
            ".",
        ),
        lineComments = listOf(
            ";",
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
        blockStyle = BlockStyle.NONE,
        declarations = listOf(
            DeclarationPattern(
                kind = SymbolKind.SECTION,
                regex = "^\\[([A-Za-z0-9_.-]+)\\]",
                nameGroup = 1,
                description = "INI section",
            ),
            DeclarationPattern(
                kind = SymbolKind.KEY,
                regex = "^([A-Za-z_][A-Za-z0-9_.-]*)\\s*=",
                nameGroup = 1,
                description = "INI key",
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
                trigger = "pair",
                title = "INI key value",
                body = listOf(
                    "\u00241: \u00242",
                    "\u00240",
                ),
                description = "Insert a INI entry",
            ),
            SnippetSpec(
                trigger = "section",
                title = "INI section",
                body = listOf(
                    "[\u00241]",
                    "\u00242 = \u00240",
                ),
                description = "Insert a INI section",
            ),
            SnippetSpec(
                trigger = "list",
                title = "INI list",
                body = listOf(
                    "- \u00241",
                    "- \u00242",
                    "\u00240",
                ),
                description = "Insert a INI list",
            ),
            SnippetSpec(
                trigger = "comment",
                title = "INI comment",
                body = listOf(
                    "# \u00241",
                    "\u00240",
                ),
                description = "Insert a INI comment",
            ),
        ),
        diagnosticRules = listOf(
            LanguageDiagnosticRule(
                id = "ini-forbidden",
                regex = "password",
                message = "'password' is discouraged in INI",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "ini-plaintext-password",
                regex = "password\\s*=",
                message = "Plaintext passwords in config files leak",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "ini-todo-marker",
                regex = "\\bTODO\\b",
                message = "Unresolved TODO in INI source",
                severity = Severity.INFO,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "ini-long-identifier",
                regex = "\\b[A-Za-z_][A-Za-z0-9_]{40,}\\b",
                message = "Identifier longer than 40 characters in INI",
                severity = Severity.HINT,
                negated = false,
            ),
        ),
        sampleLines = listOf(
            "[server]",
            "host = localhost",
            "port = 8080",
            "debug = false",
            "[logging]",
            "level = info",
        ),
        debugPrintToken = null,
        forbiddenTokens = listOf(
            "password",
        ),
    ),
)

/** Grammar sketch for INI: declarations, statements and expressions. */
public fun iniGrammar(): Grammar = grammar("ini", "Program") {
    rule("Program") {
        alt("Declaration", "Program")
        epsilon()
    }
    rule("Declaration") {
        alt("'['", "Identifier", "Block")
        alt("']'", "Identifier", "Group", "Block")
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
        alt("'='", "Expression", "Block")
        alt("';'", "Expression")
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

/** Java Properties language definition for the expansion parser catalog. */
public val propertiesSpec: LanguageSpec = LanguageSpec(
    identity = LanguageIdentity(
        id = "properties",
        displayName = "Java Properties",
        extensions = listOf(
            "properties",
            "props",
        ),
        fileNames = listOf(),
        mimeTypes = listOf(
            "text/x-properties",
        ),
        aliases = listOf(
            "properties",
        ),
    ),
    lexical = LexicalSpec(
        keywords = setOf(
            "true",
            "false",
        ),
        typeNames = setOf(
            "string",
            "integer",
            "boolean",
        ),
        builtins = setOf(
            "spring",
            "datasource",
            "url",
            "username",
            "server",
            "port",
            "logging",
            "level",
            "management",
            "endpoints",
        ),
        operators = listOf(
            "=",
            ":",
            ".",
        ),
        lineComments = listOf(
            "#",
            "!",
        ),
        blockComments = listOf(),
        strings = listOf(),
        caseSensitive = true,
    ),
    structure = StructureSpec(
        blockStyle = BlockStyle.NONE,
        declarations = listOf(
            DeclarationPattern(
                kind = SymbolKind.KEY,
                regex = "^([A-Za-z_][A-Za-z0-9_.-]*)=",
                nameGroup = 1,
                description = "Property key",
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
                trigger = "pair",
                title = "Java Properties key value",
                body = listOf(
                    "\u00241: \u00242",
                    "\u00240",
                ),
                description = "Insert a Java Properties entry",
            ),
            SnippetSpec(
                trigger = "section",
                title = "Java Properties section",
                body = listOf(
                    "[\u00241]",
                    "\u00242 = \u00240",
                ),
                description = "Insert a Java Properties section",
            ),
            SnippetSpec(
                trigger = "list",
                title = "Java Properties list",
                body = listOf(
                    "- \u00241",
                    "- \u00242",
                    "\u00240",
                ),
                description = "Insert a Java Properties list",
            ),
            SnippetSpec(
                trigger = "comment",
                title = "Java Properties comment",
                body = listOf(
                    "# \u00241",
                    "\u00240",
                ),
                description = "Insert a Java Properties comment",
            ),
        ),
        diagnosticRules = listOf(
            LanguageDiagnosticRule(
                id = "properties-forbidden",
                regex = "password",
                message = "'password' is discouraged in Java Properties",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "props-password",
                regex = "password\\s*=",
                message = "Plaintext passwords in properties leak",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "properties-todo-marker",
                regex = "\\bTODO\\b",
                message = "Unresolved TODO in Java Properties source",
                severity = Severity.INFO,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "properties-long-identifier",
                regex = "\\b[A-Za-z_][A-Za-z0-9_]{40,}\\b",
                message = "Identifier longer than 40 characters in Java Properties",
                severity = Severity.HINT,
                negated = false,
            ),
        ),
        sampleLines = listOf(
            "server.port=8080",
            "spring.application.name=greeter",
            "logging.level.root=INFO",
            "management.endpoints.web.exposure.include=health",
        ),
        debugPrintToken = null,
        forbiddenTokens = listOf(
            "password",
        ),
    ),
)

/** Grammar sketch for Java Properties: declarations, statements and expressions. */
public fun propertiesGrammar(): Grammar = grammar("properties", "Program") {
    rule("Program") {
        alt("Declaration", "Program")
        epsilon()
    }
    rule("Declaration") {
        alt("'='", "Identifier", "Block")
        alt("'.'", "Identifier", "Group", "Block")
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
        alt("';'", "Expression", "Block")
        alt("'{'", "Expression")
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

/** Dockerfile language definition for the expansion parser catalog. */
public val dockerfileSpec: LanguageSpec = LanguageSpec(
    identity = LanguageIdentity(
        id = "dockerfile",
        displayName = "Dockerfile",
        extensions = listOf(
            "dockerfile",
            "containerfile",
        ),
        fileNames = listOf(
            "Dockerfile",
            "Containerfile",
        ),
        mimeTypes = listOf(
            "text/x-dockerfile",
        ),
        aliases = listOf(
            "dockerfile",
        ),
    ),
    lexical = LexicalSpec(
        keywords = setOf(
            "FROM",
            "RUN",
            "CMD",
            "LABEL",
            "MAINTAINER",
            "EXPOSE",
            "ENV",
            "ADD",
            "COPY",
            "ENTRYPOINT",
            "VOLUME",
            "USER",
            "WORKDIR",
            "ARG",
            "ONBUILD",
            "STOPSIGNAL",
            "HEALTHCHECK",
            "SHELL",
        ),
        typeNames = setOf(
            "string",
            "integer",
            "boolean",
        ),
        builtins = setOf(
            "alpine",
            "debian",
            "ubuntu",
            "python",
            "node",
            "openjdk",
            "gradle",
            "maven",
        ),
        operators = listOf(
            "=",
            "/",
            ":",
            "-",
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
        blockStyle = BlockStyle.NONE,
        declarations = listOf(
            DeclarationPattern(
                kind = SymbolKind.SECTION,
                regex = "^(FROM|RUN|COPY|ENTRYPOINT)\\b",
                nameGroup = 1,
                description = "Dockerfile instruction",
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
                title = "Dockerfile section",
                body = listOf(
                    "\u00241",
                    "\u00240",
                ),
                description = "Insert a Dockerfile section",
            ),
            SnippetSpec(
                trigger = "entry",
                title = "Dockerfile entry",
                body = listOf(
                    "\u00241 = \u00242",
                    "\u00240",
                ),
                description = "Insert a Dockerfile entry",
            ),
            SnippetSpec(
                trigger = "comment",
                title = "Dockerfile comment",
                body = listOf(
                    "# \u00241",
                    "\u00240",
                ),
                description = "Insert a Dockerfile comment",
            ),
            SnippetSpec(
                trigger = "block",
                title = "Dockerfile block",
                body = listOf(
                    "\u00241 {",
                    "  \u00240",
                    "}",
                ),
                description = "Insert a Dockerfile block",
            ),
        ),
        diagnosticRules = listOf(
            LanguageDiagnosticRule(
                id = "dockerfile-forbidden",
                regex = "latest",
                message = "'latest' is discouraged in Dockerfile",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "docker-latest-tag",
                regex = "FROM\\s+\\S+:latest",
                message = "Pin image tags instead of latest",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "dockerfile-todo-marker",
                regex = "\\bTODO\\b",
                message = "Unresolved TODO in Dockerfile source",
                severity = Severity.INFO,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "dockerfile-long-identifier",
                regex = "\\b[A-Za-z_][A-Za-z0-9_]{40,}\\b",
                message = "Identifier longer than 40 characters in Dockerfile",
                severity = Severity.HINT,
                negated = false,
            ),
        ),
        sampleLines = listOf(
            "FROM eclipse-temurin:21-jre",
            "WORKDIR /app",
            "COPY build/libs/app.jar app.jar",
            "EXPOSE 8080",
            "ENTRYPOINT [\"java\", \"-jar\", \"app.jar\"]",
        ),
        debugPrintToken = null,
        forbiddenTokens = listOf(
            "latest",
        ),
    ),
)

/** Grammar sketch for Dockerfile: declarations, statements and expressions. */
public fun dockerfileGrammar(): Grammar = grammar("dockerfile", "Program") {
    rule("Program") {
        alt("Declaration", "Program")
        epsilon()
    }
    rule("Declaration") {
        alt("'='", "Identifier", "Block")
        alt("';'", "Identifier", "Group", "Block")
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
        alt("'{'", "Expression", "Block")
        alt("'}'", "Expression")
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
