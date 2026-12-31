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

/** Gitignore language definition for the expansion parser catalog. */
public val gitignoreSpec: LanguageSpec = LanguageSpec(
    identity = LanguageIdentity(
        id = "gitignore",
        displayName = "Gitignore",
        extensions = listOf(
            "gitignore",
            "dockerignore",
        ),
        fileNames = listOf(
            ".gitignore",
            ".dockerignore",
        ),
        mimeTypes = listOf(
            "text/x-gitignore",
        ),
        aliases = listOf(
            "gitignore",
        ),
    ),
    lexical = LexicalSpec(
        keywords = setOf(
            "build",
            "target",
            "node_modules",
            "dist",
            "out",
            "coverage",
            "tmp",
            "log",
        ),
        typeNames = setOf(
            "pattern",
            "negation",
            "directory",
            "glob",
        ),
        builtins = setOf(
            "DS_Store",
            "idea",
            "vscode",
            "gradle",
        ),
        operators = listOf(
            "*",
            "?",
            "!",
            "/",
            "[",
            "]",
        ),
        lineComments = listOf(
            "#",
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
                regex = "^([A-Za-z0-9_.-]+)/?\u0024",
                nameGroup = 1,
                description = "Ignore pattern",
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
                title = "Gitignore key value",
                body = listOf(
                    "\u00241: \u00242",
                    "\u00240",
                ),
                description = "Insert a Gitignore entry",
            ),
            SnippetSpec(
                trigger = "section",
                title = "Gitignore section",
                body = listOf(
                    "[\u00241]",
                    "\u00242 = \u00240",
                ),
                description = "Insert a Gitignore section",
            ),
            SnippetSpec(
                trigger = "list",
                title = "Gitignore list",
                body = listOf(
                    "- \u00241",
                    "- \u00242",
                    "\u00240",
                ),
                description = "Insert a Gitignore list",
            ),
            SnippetSpec(
                trigger = "comment",
                title = "Gitignore comment",
                body = listOf(
                    "# \u00241",
                    "\u00240",
                ),
                description = "Insert a Gitignore comment",
            ),
        ),
        diagnosticRules = listOf(
            LanguageDiagnosticRule(
                id = "gitignore-star",
                regex = "^\\*\u0024",
                message = "Ignoring everything hides new files",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "gitignore-todo-marker",
                regex = "\\bTODO\\b",
                message = "Unresolved TODO in Gitignore source",
                severity = Severity.INFO,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "gitignore-long-identifier",
                regex = "\\b[A-Za-z_][A-Za-z0-9_]{40,}\\b",
                message = "Identifier longer than 40 characters in Gitignore",
                severity = Severity.HINT,
                negated = false,
            ),
        ),
        sampleLines = listOf(
            "build/",
            "*.log",
            ".gradle/",
            "local.properties",
            "!keep.log",
        ),
        debugPrintToken = null,
        forbiddenTokens = listOf(),
    ),
)

/** Grammar sketch for Gitignore: declarations, statements and expressions. */
public fun gitignoreGrammar(): Grammar = grammar("gitignore", "Program") {
    rule("Program") {
        alt("Declaration", "Program")
        epsilon()
    }
    rule("Declaration") {
        alt("'*'", "Identifier", "Block")
        alt("'/'", "Identifier", "Group", "Block")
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

/** Environment File language definition for the expansion parser catalog. */
public val envfileSpec: LanguageSpec = LanguageSpec(
    identity = LanguageIdentity(
        id = "envfile",
        displayName = "Environment File",
        extensions = listOf(
            "env",
        ),
        fileNames = listOf(
            ".env",
        ),
        mimeTypes = listOf(
            "text/x-envfile",
        ),
        aliases = listOf(
            "envfile",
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
            "url",
        ),
        builtins = setOf(
            "DATABASE_URL",
            "API_KEY",
            "SECRET_KEY",
            "PORT",
            "HOST",
            "DEBUG",
            "LOG_LEVEL",
            "NODE_ENV",
            "JAVA_HOME",
        ),
        operators = listOf(
            "=",
            "\u0024",
            "{",
            "}",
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
        blockStyle = BlockStyle.NONE,
        declarations = listOf(
            DeclarationPattern(
                kind = SymbolKind.KEY,
                regex = "^([A-Z_][A-Z0-9_]*)=",
                nameGroup = 1,
                description = "Environment variable",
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
                title = "Environment File key value",
                body = listOf(
                    "\u00241: \u00242",
                    "\u00240",
                ),
                description = "Insert a Environment File entry",
            ),
            SnippetSpec(
                trigger = "section",
                title = "Environment File section",
                body = listOf(
                    "[\u00241]",
                    "\u00242 = \u00240",
                ),
                description = "Insert a Environment File section",
            ),
            SnippetSpec(
                trigger = "list",
                title = "Environment File list",
                body = listOf(
                    "- \u00241",
                    "- \u00242",
                    "\u00240",
                ),
                description = "Insert a Environment File list",
            ),
            SnippetSpec(
                trigger = "comment",
                title = "Environment File comment",
                body = listOf(
                    "# \u00241",
                    "\u00240",
                ),
                description = "Insert a Environment File comment",
            ),
        ),
        diagnosticRules = listOf(
            LanguageDiagnosticRule(
                id = "envfile-forbidden",
                regex = "SECRET",
                message = "'SECRET' is discouraged in Environment File",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "env-secret",
                regex = "(SECRET|PASSWORD|TOKEN)\\s*=",
                message = "Secrets in env files leak via version control",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "envfile-todo-marker",
                regex = "\\bTODO\\b",
                message = "Unresolved TODO in Environment File source",
                severity = Severity.INFO,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "envfile-long-identifier",
                regex = "\\b[A-Za-z_][A-Za-z0-9_]{40,}\\b",
                message = "Identifier longer than 40 characters in Environment File",
                severity = Severity.HINT,
                negated = false,
            ),
        ),
        sampleLines = listOf(
            "PORT=8080",
            "HOST=localhost",
            "DEBUG=false",
            "LOG_LEVEL=info",
        ),
        debugPrintToken = null,
        forbiddenTokens = listOf(
            "SECRET",
        ),
    ),
)

/** Grammar sketch for Environment File: declarations, statements and expressions. */
public fun envfileGrammar(): Grammar = grammar("envfile", "Program") {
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

/** NGINX Configuration language definition for the expansion parser catalog. */
public val nginxSpec: LanguageSpec = LanguageSpec(
    identity = LanguageIdentity(
        id = "nginx",
        displayName = "NGINX Configuration",
        extensions = listOf(
            "conf",
            "nginx",
        ),
        fileNames = listOf(
            "nginx.conf",
        ),
        mimeTypes = listOf(
            "text/x-nginx",
        ),
        aliases = listOf(
            "nginx",
        ),
    ),
    lexical = LexicalSpec(
        keywords = setOf(
            "server",
            "location",
            "listen",
            "server_name",
            "root",
            "index",
            "try_files",
            "proxy_pass",
            "proxy_set_header",
            "upstream",
            "return",
            "rewrite",
            "if",
            "set",
            "add_header",
            "expires",
            "gzip",
            "ssl_certificate",
            "ssl_certificate_key",
            "access_log",
            "error_log",
            "worker_processes",
            "events",
            "http",
            "types",
            "include",
            "charset",
            "client_max_body_size",
            "keepalive_timeout",
            "sendfile",
            "tcp_nopush",
        ),
        typeNames = setOf(
            "string",
            "integer",
            "boolean",
            "path",
        ),
        builtins = setOf(
            "host",
            "http_host",
            "remote_addr",
            "scheme",
            "request_uri",
            "uri",
            "args",
        ),
        operators = listOf(
            "=",
            ";",
            "{",
            "}",
            "\u0024",
            "/",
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
        blockStyle = BlockStyle.BRACES,
        declarations = listOf(
            DeclarationPattern(
                kind = SymbolKind.SECTION,
                regex = "^\\s*(server|location|upstream|events|http)\\b",
                nameGroup = 1,
                description = "NGINX block",
            ),
            DeclarationPattern(
                kind = SymbolKind.KEY,
                regex = "^\\s*([a-z_]+)\\s+[^;]+;",
                nameGroup = 1,
                description = "NGINX directive",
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
                title = "NGINX Configuration function",
                body = listOf(
                    "fun \u00241(\u00242) {",
                    "    \u00240",
                    "}",
                ),
                description = "Define a NGINX Configuration function",
            ),
            SnippetSpec(
                trigger = "if",
                title = "NGINX Configuration conditional",
                body = listOf(
                    "if (\u00241) {",
                    "    \u00242",
                    "} else {",
                    "    \u00240",
                    "}",
                ),
                description = "NGINX Configuration if/else",
            ),
            SnippetSpec(
                trigger = "for",
                title = "NGINX Configuration loop",
                body = listOf(
                    "for (\u00241) {",
                    "    \u00240",
                    "}",
                ),
                description = "NGINX Configuration for loop",
            ),
            SnippetSpec(
                trigger = "class",
                title = "NGINX Configuration class",
                body = listOf(
                    "class \u00241 {",
                    "    \u00240",
                    "}",
                ),
                description = "Define a NGINX Configuration class",
            ),
        ),
        diagnosticRules = listOf(
            LanguageDiagnosticRule(
                id = "nginx-forbidden",
                regex = "ssl\\ on",
                message = "'ssl on' is discouraged in NGINX Configuration",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "nginx-ssl-on",
                regex = "^\\s*ssl\\s+on;",
                message = "The ssl directive is deprecated; use listen ssl",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "nginx-type-name-case",
                regex = "\\bclass\\s+[a-z]",
                message = "NGINX Configuration type names should start with an uppercase letter",
                severity = Severity.HINT,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "nginx-empty-block",
                regex = "\\{\\s*\\}",
                message = "Empty block in NGINX Configuration; add a comment or remove it",
                severity = Severity.HINT,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "nginx-long-identifier",
                regex = "\\b[A-Za-z_][A-Za-z0-9_]{40,}\\b",
                message = "Identifier longer than 40 characters in NGINX Configuration",
                severity = Severity.HINT,
                negated = false,
            ),
        ),
        sampleLines = listOf(
            "server {",
            "    listen 80;",
            "    server_name example.com;",
            "    root /var/www/html;",
            "    location / {",
            "        try_files \u0024uri \u0024uri/ =404;",
            "    }",
            "}",
        ),
        debugPrintToken = null,
        forbiddenTokens = listOf(),
    ),
)

/** Grammar sketch for NGINX Configuration: declarations, statements and expressions. */
public fun nginxGrammar(): Grammar = grammar("nginx", "Program") {
    rule("Program") {
        alt("Declaration", "Program")
        epsilon()
    }
    rule("Declaration") {
        alt("'{'", "Identifier", "Block")
        alt("'}'", "Identifier", "Group", "Block")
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

/** systemd Unit language definition for the expansion parser catalog. */
public val systemdSpec: LanguageSpec = LanguageSpec(
    identity = LanguageIdentity(
        id = "systemd",
        displayName = "systemd Unit",
        extensions = listOf(
            "service",
            "socket",
            "timer",
            "mount",
            "target",
        ),
        fileNames = listOf(),
        mimeTypes = listOf(
            "text/x-systemd",
        ),
        aliases = listOf(
            "systemd",
        ),
    ),
    lexical = LexicalSpec(
        keywords = setOf(
            "Unit",
            "Description",
            "Documentation",
            "After",
            "Before",
            "Requires",
            "Wants",
            "Conflicts",
            "Service",
            "Type",
            "ExecStart",
            "ExecStop",
            "ExecReload",
            "Restart",
            "RestartSec",
            "User",
            "Group",
            "WorkingDirectory",
            "Environment",
            "EnvironmentFile",
            "StandardOutput",
            "StandardError",
            "Install",
            "WantedBy",
            "RequiredBy",
            "Also",
            "Alias",
        ),
        typeNames = setOf(
            "simple",
            "forking",
            "oneshot",
            "notify",
            "idle",
            "exec",
        ),
        builtins = setOf(
            "network.target",
            "multi-user.target",
            "graphical.target",
            "timers.target",
            "sockets.target",
        ),
        operators = listOf(
            "=",
            ".",
            "-",
            "/",
        ),
        lineComments = listOf(
            "#",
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
                kind = SymbolKind.SECTION,
                regex = "^\\[([A-Za-z]+)\\]",
                nameGroup = 1,
                description = "systemd section",
            ),
            DeclarationPattern(
                kind = SymbolKind.KEY,
                regex = "^([A-Za-z]+)=",
                nameGroup = 1,
                description = "systemd directive",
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
                title = "systemd Unit section",
                body = listOf(
                    "\u00241",
                    "\u00240",
                ),
                description = "Insert a systemd Unit section",
            ),
            SnippetSpec(
                trigger = "entry",
                title = "systemd Unit entry",
                body = listOf(
                    "\u00241 = \u00242",
                    "\u00240",
                ),
                description = "Insert a systemd Unit entry",
            ),
            SnippetSpec(
                trigger = "comment",
                title = "systemd Unit comment",
                body = listOf(
                    "# \u00241",
                    "\u00240",
                ),
                description = "Insert a systemd Unit comment",
            ),
            SnippetSpec(
                trigger = "block",
                title = "systemd Unit block",
                body = listOf(
                    "\u00241 {",
                    "  \u00240",
                    "}",
                ),
                description = "Insert a systemd Unit block",
            ),
        ),
        diagnosticRules = listOf(
            LanguageDiagnosticRule(
                id = "systemd-forbidden",
                regex = "User=root",
                message = "'User=root' is discouraged in systemd Unit",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "systemd-root-user",
                regex = "^User=root",
                message = "Running as root widens the blast radius",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "systemd-todo-marker",
                regex = "\\bTODO\\b",
                message = "Unresolved TODO in systemd Unit source",
                severity = Severity.INFO,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "systemd-long-identifier",
                regex = "\\b[A-Za-z_][A-Za-z0-9_]{40,}\\b",
                message = "Identifier longer than 40 characters in systemd Unit",
                severity = Severity.HINT,
                negated = false,
            ),
        ),
        sampleLines = listOf(
            "[Unit]",
            "Description=Greeter service",
            "After=network.target",
            "[Service]",
            "Type=simple",
            "ExecStart=/usr/bin/greeter",
            "Restart=on-failure",
            "[Install]",
            "WantedBy=multi-user.target",
        ),
        debugPrintToken = null,
        forbiddenTokens = listOf(),
    ),
)

/** Grammar sketch for systemd Unit: declarations, statements and expressions. */
public fun systemdGrammar(): Grammar = grammar("systemd", "Program") {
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
