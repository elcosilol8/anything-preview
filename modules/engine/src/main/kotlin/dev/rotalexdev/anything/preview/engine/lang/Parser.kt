package dev.rotalexdev.anything.preview.engine.lang

/**
 * Recursive-descent parser for the bounded Kotlin dialect, with Pratt
 * precedence for expressions. Newlines terminate statements except where
 * Kotlin allows continuation (after operators, dots, commas, open
 * brackets); that rule is implemented by [skipNewlines] call sites rather
 * than a separate semicolon-inference pass.
 */
public class LangParser(internal val tokens: List<Token>, internal val file: String) {
    internal var index: Int = 0

    public fun parseFile(): LangFile {
        skipNewlines()
        var packageName = ""
        if (matchKeyword("package")) {
            packageName = qualifiedName()
            skipNewlines()
        }
        val imports = mutableListOf<ImportDecl>()
        while (peek().isIdentText("import")) {
            imports += parseImport()
            skipNewlines()
        }
        val declarations = mutableListOf<MemberDecl>()
        while (!atEof()) {
            skipNewlines()
            if (atEof()) break
            declarations += parseTopLevelDecl()
            skipNewlines()
        }
        return LangFile(file, packageName, imports, declarations)
    }

    private fun parseImport(): ImportDecl {
        advance()
        val path = StringBuilder(expectIdent())
        var star = false
        while (matchSymbol(".")) {
            if (matchSymbol("*")) {
                star = true
                break
            }
            path.append('.').append(expectIdentOrKeyword())
        }
        var alias: String? = null
        if (peek().isIdentText("as")) {
            advance()
            alias = expectIdent()
        }
        return ImportDecl(path.toString(), alias, star)
    }

    internal fun qualifiedName(): String {
        val sb = StringBuilder(expectIdentOrKeyword())
        while (peek().isSymbol(".") && peekAt(1).kind != TokenKind.EOF) {
            advance()
            sb.append('.').append(expectIdentOrKeyword())
        }
        return sb.toString()
    }

    // -- token helpers -----------------------------------------------------

    internal fun peek(): Token = tokens[minOf(index, tokens.lastIndex)]

    internal fun peekAt(ahead: Int): Token = tokens[minOf(index + ahead, tokens.lastIndex)]

    internal fun advance(): Token {
        val token = peek()
        if (index < tokens.lastIndex) index++
        return token
    }

    internal fun atEof(): Boolean = peek().kind == TokenKind.EOF

    internal fun fail(message: String): Nothing =
        throw LangParseException("$message, found '${peek().text}'", peek().span)

    internal fun skipNewlines() {
        while (peek().kind == TokenKind.NEWLINE || peek().isSymbol(";")) advance()
    }

    internal fun matchSymbol(symbol: String): Boolean {
        if (!peek().isSymbol(symbol)) return false
        advance()
        return true
    }

    internal fun matchKeyword(word: String): Boolean {
        if (!peek().isKeyword(word)) return false
        advance()
        return true
    }

    internal fun matchIdentText(text: String): Boolean {
        if (!peek().isIdentText(text)) return false
        advance()
        return true
    }

    internal fun expectSymbol(symbol: String): Token {
        if (!peek().isSymbol(symbol)) fail("expected '$symbol'")
        return advance()
    }

    internal fun expectIdent(): String {
        if (peek().kind != TokenKind.IDENT) fail("expected identifier")
        return advance().text
    }

    internal fun expectIdentOrKeyword(): String {
        if (peek().kind != TokenKind.IDENT && peek().kind != TokenKind.KEYWORD) {
            fail("expected identifier")
        }
        return advance().text
    }
}

internal fun Token.isIdentText(text: String): Boolean = kind == TokenKind.IDENT && this.text == text

internal fun Token.startsExpression(): Boolean = when (kind) {
    TokenKind.INT, TokenKind.LONG, TokenKind.DOUBLE, TokenKind.FLOAT,
    TokenKind.CHAR, TokenKind.STRING, TokenKind.IDENT,
    -> true
    TokenKind.KEYWORD -> text in setOf("true", "false", "null", "this", "if", "when", "try")
    TokenKind.SYMBOL -> text == "(" || text == "{" || text == "-" || text == "!"
    else -> false
}
