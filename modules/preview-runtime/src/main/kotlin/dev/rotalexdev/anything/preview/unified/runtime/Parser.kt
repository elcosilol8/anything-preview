package dev.rotalexdev.anything.preview.unified.runtime

/**
 * Recursive-descent parser for expression source text.
 *
 * Grammar (lowest to highest precedence):
 * ```
 * expr     := let | if | lambda | or
 * let      := ("let" | "letrec") IDENT "=" expr "in" expr
 * if       := "if" "(" expr ")" expr "else" expr
 * lambda   := "fn" "(" [IDENT ("," IDENT)*] ")" "=>" expr
 * or       := and ("||" and)*
 * and      := equality ("&&" equality)*
 * equality := comparison (("==" | "!=") comparison)*
 * comparison := additive (("<"|"<="|">"|">="|"in") additive)*
 * additive := multiplicative (("+"|"-") multiplicative)*
 * multiplicative := unary (("*"|"/"|"%") unary)*
 * unary    := ("-"|"!") unary | postfix
 * postfix  := primary ( "(" args ")" | "[" expr "]" | "." IDENT )*
 * primary  := NUMBER | STRING | "true" | "false" | "null" | IDENT
 *           | "(" expr ")" | "[" [expr ("," expr)*] "]"
 *           | "{" [(IDENT|STRING) ":" expr ("," ...)*] "}"
 * ```
 * `//` line comments are skipped. Strings are double-quoted with the usual
 * escapes (`\n`, `\t`, `\"`, `\\`, `\uXXXX`); there is no interpolation —
 * use `+` concatenation, which keeps evaluation order obvious.
 *
 * The parser is total: malformed input throws [ParseException] with the
 * position, never an index error. Nesting depth is capped so hostile source
 * cannot overflow the stack before the [Budget] ever sees it.
 */
public object ExprParser {
    public const val MAX_DEPTH: Int = 256

    public fun parse(source: String): Expr {
        val parser = Parser(Lexer(source).tokenize())
        val expr = parser.parseExpr(depth = 0)
        parser.expectEnd()
        return expr
    }
}

private enum class TokenKind {
    NUMBER,
    STRING,
    IDENT,
    LET,
    LETREC,
    IN_KW,
    IF,
    ELSE,
    FN,
    TRUE,
    FALSE,
    NULL,
    PLUS,
    MINUS,
    STAR,
    SLASH,
    PERCENT,
    EQ,
    NEQ,
    LT,
    LTE,
    GT,
    GTE,
    AND,
    OR,
    NOT,
    ASSIGN,
    ARROW,
    LPAREN,
    RPAREN,
    LBRACKET,
    RBRACKET,
    LBRACE,
    RBRACE,
    COMMA,
    COLON,
    DOT,
    EOF,
}

private data class Token(val kind: TokenKind, val text: String, val pos: SourcePos)

private class Lexer(private val source: String) {
    private var index = 0
    private var line = 1
    private var column = 1

    fun tokenize(): List<Token> {
        val tokens = mutableListOf<Token>()
        while (true) {
            skipWhitespaceAndComments()
            val pos = SourcePos(line, column)
            if (index >= source.length) {
                tokens += Token(TokenKind.EOF, "", pos)
                return tokens
            }
            val ch = source[index]
            tokens += when {
                ch.isDigit() -> lexNumber(pos)
                ch == '"' -> lexString(pos)
                ch.isLetter() || ch == '_' -> lexIdent(pos)
                else -> lexSymbol(pos)
            }
        }
    }

    private fun advance(): Char {
        val ch = source[index++]
        if (ch == '\n') {
            line++
            column = 1
        } else {
            column++
        }
        return ch
    }

    private fun peek(offset: Int = 0): Char? = source.getOrNull(index + offset)

    private fun skipWhitespaceAndComments() {
        while (true) {
            val ch = peek() ?: return
            when {
                ch.isWhitespace() -> advance()
                ch == '/' && peek(1) == '/' -> while (peek() != null && peek() != '\n') advance()
                else -> return
            }
        }
    }

    private fun lexNumber(pos: SourcePos): Token {
        val start = index
        while (peek()?.isDigit() == true) advance()
        if (peek() == '.' && peek(1)?.isDigit() == true) {
            advance()
            while (peek()?.isDigit() == true) advance()
        }
        if (peek() == 'e' || peek() == 'E') {
            val signOffset = if (peek(1) == '+' || peek(1) == '-') 2 else 1
            if (peek(signOffset)?.isDigit() == true) {
                repeat(signOffset) { advance() }
                while (peek()?.isDigit() == true) advance()
            }
        }
        return Token(TokenKind.NUMBER, source.substring(start, index), pos)
    }

    private fun lexString(pos: SourcePos): Token {
        advance() // opening quote
        val text = StringBuilder()
        while (true) {
            val ch = peek() ?: throw ParseException("Unterminated string literal", pos)
            when (ch) {
                '"' -> {
                    advance()
                    return Token(TokenKind.STRING, text.toString(), pos)
                }
                '\n' -> throw ParseException("Unterminated string literal", pos)
                '\\' -> {
                    advance()
                    text.append(lexEscape(pos))
                }
                else -> text.append(advance())
            }
        }
    }

    private fun lexEscape(pos: SourcePos): Char {
        val esc = peek() ?: throw ParseException("Unterminated escape sequence", pos)
        advance()
        return when (esc) {
            'n' -> '\n'
            't' -> '\t'
            'r' -> '\r'
            '"' -> '"'
            '\\' -> '\\'
            '/' -> '/'
            'u' -> {
                val hex = buildString {
                    repeat(4) {
                        val digit = peek() ?: throw ParseException("Truncated \\u escape", pos)
                        append(digit)
                        advance()
                    }
                }
                hex.toIntOrNull(16)?.toChar()
                    ?: throw ParseException("Invalid \\u escape '$hex'", pos)
            }
            else -> throw ParseException("Unknown escape '\\$esc'", pos)
        }
    }

    private fun lexIdent(pos: SourcePos): Token {
        val start = index
        while (peek()?.let { it.isLetterOrDigit() || it == '_' } == true) advance()
        val text = source.substring(start, index)
        val kind = when (text) {
            "let" -> TokenKind.LET
            "letrec" -> TokenKind.LETREC
            "in" -> TokenKind.IN_KW
            "if" -> TokenKind.IF
            "else" -> TokenKind.ELSE
            "fn" -> TokenKind.FN
            "true" -> TokenKind.TRUE
            "false" -> TokenKind.FALSE
            "null" -> TokenKind.NULL
            else -> TokenKind.IDENT
        }
        return Token(kind, text, pos)
    }

    private fun lexSymbol(pos: SourcePos): Token {
        val ch = advance()
        SINGLE_CHAR_TOKENS[ch]?.let { return Token(it, ch.toString(), pos) }
        fun two(second: Char, kind: TokenKind, single: TokenKind): Token = if (peek() == second) {
            advance()
            Token(kind, "$ch$second", pos)
        } else {
            Token(single, ch.toString(), pos)
        }
        return when (ch) {
            '=' -> when (peek()) {
                '=' -> {
                    advance()
                    Token(TokenKind.EQ, "==", pos)
                }
                '>' -> {
                    advance()
                    Token(TokenKind.ARROW, "=>", pos)
                }
                else -> Token(TokenKind.ASSIGN, "=", pos)
            }
            '!' -> two('=', TokenKind.NEQ, TokenKind.NOT)
            '<' -> two('=', TokenKind.LTE, TokenKind.LT)
            '>' -> two('=', TokenKind.GTE, TokenKind.GT)
            '&', '|' -> {
                if (peek() == ch) {
                    advance()
                    Token(if (ch == '&') TokenKind.AND else TokenKind.OR, "$ch$ch", pos)
                } else {
                    throw ParseException("Unexpected '$ch' (did you mean '$ch$ch'?)", pos)
                }
            }
            else -> throw ParseException("Unexpected character '$ch'", pos)
        }
    }

    private companion object {
        val SINGLE_CHAR_TOKENS: Map<Char, TokenKind> = mapOf(
            '+' to TokenKind.PLUS,
            '-' to TokenKind.MINUS,
            '*' to TokenKind.STAR,
            '/' to TokenKind.SLASH,
            '%' to TokenKind.PERCENT,
            '(' to TokenKind.LPAREN,
            ')' to TokenKind.RPAREN,
            '[' to TokenKind.LBRACKET,
            ']' to TokenKind.RBRACKET,
            '{' to TokenKind.LBRACE,
            '}' to TokenKind.RBRACE,
            ',' to TokenKind.COMMA,
            ':' to TokenKind.COLON,
            '.' to TokenKind.DOT,
        )
    }
}

private class Parser(private val tokens: List<Token>) {
    private var index = 0

    /**
     * False while parsing a let value, where `in` is the binding separator,
     * not the membership operator: `let x = 4 in x` must not parse the value
     * as `4 in x`. Parenthesize to use membership inside a let value.
     */
    private var inOperatorEnabled = true

    private val current: Token get() = tokens[index]

    private fun advance(): Token = tokens[index++]

    private fun match(kind: TokenKind): Token? = if (current.kind == kind) advance() else null

    private fun expect(kind: TokenKind, what: String): Token {
        if (current.kind != kind) {
            throw ParseException("Expected $what but found ${describe(current)}", current.pos)
        }
        return advance()
    }

    fun expectEnd() {
        if (current.kind != TokenKind.EOF) {
            throw ParseException("Unexpected ${describe(current)} after expression", current.pos)
        }
    }

    private fun describe(token: Token): String = when (token.kind) {
        TokenKind.EOF -> "end of input"
        TokenKind.STRING -> "string \"${token.text}\""
        else -> "'${token.text}'"
    }

    private fun checkDepth(depth: Int) {
        if (depth > ExprParser.MAX_DEPTH) {
            throw ParseException("Expression nested deeper than ${ExprParser.MAX_DEPTH} levels", current.pos)
        }
    }

    fun parseExpr(depth: Int): Expr {
        checkDepth(depth)
        return when (current.kind) {
            TokenKind.LET, TokenKind.LETREC -> parseLet(depth)
            TokenKind.IF -> parseIf(depth)
            TokenKind.FN -> parseLambda(depth)
            else -> parseOr(depth)
        }
    }

    private fun parseLet(depth: Int): Expr {
        val keyword = advance()
        val name = expect(TokenKind.IDENT, "a variable name after '${keyword.text}'")
        expect(TokenKind.ASSIGN, "'=' in let binding")
        val outerInEnabled = inOperatorEnabled
        inOperatorEnabled = false
        val value = parseExpr(depth + 1)
        inOperatorEnabled = outerInEnabled
        expect(TokenKind.IN_KW, "'in' after let value")
        val body = parseExpr(depth + 1)
        return Expr.Let(name.text, value, body, recursive = keyword.kind == TokenKind.LETREC, pos = keyword.pos)
    }

    private fun parseIf(depth: Int): Expr {
        val keyword = advance()
        expect(TokenKind.LPAREN, "'(' after 'if'")
        val condition = parseExpr(depth + 1)
        expect(TokenKind.RPAREN, "')' after if condition")
        val thenBranch = parseExpr(depth + 1)
        expect(TokenKind.ELSE, "'else' (if expressions require both branches)")
        val elseBranch = parseExpr(depth + 1)
        return Expr.If(condition, thenBranch, elseBranch, pos = keyword.pos)
    }

    private fun parseLambda(depth: Int): Expr {
        val keyword = advance()
        expect(TokenKind.LPAREN, "'(' after 'fn'")
        val params = mutableListOf<String>()
        if (current.kind != TokenKind.RPAREN) {
            params += expect(TokenKind.IDENT, "a parameter name").text
            while (match(TokenKind.COMMA) != null) {
                params += expect(TokenKind.IDENT, "a parameter name after ','").text
            }
        }
        expect(TokenKind.RPAREN, "')' after parameters")
        expect(TokenKind.ARROW, "'=>' after parameters")
        if (params.size != params.toSet().size) {
            throw ParseException("Duplicate parameter name in lambda", keyword.pos)
        }
        val body = parseExpr(depth + 1)
        return Expr.Lambda(params, body, pos = keyword.pos)
    }

    private fun parseBinaryLevel(depth: Int, ops: Map<TokenKind, BinaryOp>, next: (Int) -> Expr): Expr {
        var left = next(depth)
        while (true) {
            val op = ops[current.kind] ?: return left
            val token = advance()
            val right = next(depth + 1)
            left = Expr.Binary(op, left, right, pos = token.pos)
        }
    }

    private fun parseOr(depth: Int): Expr = parseBinaryLevel(depth, mapOf(TokenKind.OR to BinaryOp.OR)) { parseAnd(it) }

    private fun parseAnd(depth: Int): Expr =
        parseBinaryLevel(depth, mapOf(TokenKind.AND to BinaryOp.AND)) { parseEquality(it) }

    private fun parseEquality(depth: Int): Expr = parseBinaryLevel(
        depth,
        mapOf(TokenKind.EQ to BinaryOp.EQUAL, TokenKind.NEQ to BinaryOp.NOT_EQUAL),
    ) { parseComparison(it) }

    private fun parseComparison(depth: Int): Expr {
        val ops = mutableMapOf(
            TokenKind.LT to BinaryOp.LESS,
            TokenKind.LTE to BinaryOp.LESS_EQUAL,
            TokenKind.GT to BinaryOp.GREATER,
            TokenKind.GTE to BinaryOp.GREATER_EQUAL,
        )
        if (inOperatorEnabled) ops[TokenKind.IN_KW] = BinaryOp.IN
        return parseBinaryLevel(depth, ops) { parseAdditive(it) }
    }

    private fun parseAdditive(depth: Int): Expr = parseBinaryLevel(
        depth,
        mapOf(TokenKind.PLUS to BinaryOp.ADD, TokenKind.MINUS to BinaryOp.SUBTRACT),
    ) { parseMultiplicative(it) }

    private fun parseMultiplicative(depth: Int): Expr = parseBinaryLevel(
        depth,
        mapOf(
            TokenKind.STAR to BinaryOp.MULTIPLY,
            TokenKind.SLASH to BinaryOp.DIVIDE,
            TokenKind.PERCENT to BinaryOp.MODULO,
        ),
    ) { parseUnary(it) }

    private fun parseUnary(depth: Int): Expr {
        checkDepth(depth)
        val token = current
        return when (token.kind) {
            TokenKind.MINUS -> {
                advance()
                Expr.Unary(UnaryOp.NEGATE, parseUnary(depth + 1), pos = token.pos)
            }
            TokenKind.NOT -> {
                advance()
                Expr.Unary(UnaryOp.NOT, parseUnary(depth + 1), pos = token.pos)
            }
            else -> parsePostfix(depth)
        }
    }

    private fun parsePostfix(depth: Int): Expr {
        var expr = parsePrimary(depth)
        while (true) {
            expr = when (current.kind) {
                TokenKind.LPAREN -> {
                    val open = advance()
                    val args = mutableListOf<Expr>()
                    if (current.kind != TokenKind.RPAREN) {
                        args += parseExpr(depth + 1)
                        while (match(TokenKind.COMMA) != null) args += parseExpr(depth + 1)
                    }
                    expect(TokenKind.RPAREN, "')' after arguments")
                    Expr.Call(expr, args, pos = open.pos)
                }
                TokenKind.LBRACKET -> {
                    val open = advance()
                    val indexExpr = parseExpr(depth + 1)
                    expect(TokenKind.RBRACKET, "']' after index")
                    Expr.Index(expr, indexExpr, pos = open.pos)
                }
                TokenKind.DOT -> {
                    val dot = advance()
                    val name = expect(TokenKind.IDENT, "a member name after '.'")
                    Expr.Member(expr, name.text, pos = dot.pos)
                }
                else -> return expr
            }
        }
    }

    private fun parsePrimary(depth: Int): Expr {
        val token = current
        return when (token.kind) {
            TokenKind.NUMBER -> {
                advance()
                val number = token.text.toDoubleOrNull()
                    ?: throw ParseException("Invalid number '${token.text}'", token.pos)
                Expr.Literal(Value.Num(number), pos = token.pos)
            }
            TokenKind.STRING -> {
                advance()
                Expr.Literal(Value.Str(token.text), pos = token.pos)
            }
            TokenKind.TRUE -> {
                advance()
                Expr.Literal(Value.Bool(true), pos = token.pos)
            }
            TokenKind.FALSE -> {
                advance()
                Expr.Literal(Value.Bool(false), pos = token.pos)
            }
            TokenKind.NULL -> {
                advance()
                Expr.Literal(Value.Null, pos = token.pos)
            }
            TokenKind.IDENT -> {
                advance()
                Expr.Var(token.text, pos = token.pos)
            }
            TokenKind.LPAREN -> {
                advance()
                val inner = parseExpr(depth + 1)
                expect(TokenKind.RPAREN, "')'")
                inner
            }
            TokenKind.LBRACKET -> parseListLit(depth, token)
            TokenKind.LBRACE -> parseMapLit(depth, token)
            // let/if/fn are also valid in operand position: `1 + if (c) 2 else 3`.
            TokenKind.LET, TokenKind.LETREC, TokenKind.IF, TokenKind.FN -> parseExpr(depth + 1)
            else -> throw ParseException("Expected an expression but found ${describe(token)}", token.pos)
        }
    }

    private fun parseListLit(depth: Int, open: Token): Expr {
        advance()
        val items = mutableListOf<Expr>()
        if (current.kind != TokenKind.RBRACKET) {
            items += parseExpr(depth + 1)
            while (match(TokenKind.COMMA) != null) {
                if (current.kind == TokenKind.RBRACKET) break // trailing comma
                items += parseExpr(depth + 1)
            }
        }
        expect(TokenKind.RBRACKET, "']' after list items")
        return Expr.ListLit(items, pos = open.pos)
    }

    private fun parseMapLit(depth: Int, open: Token): Expr {
        advance()
        val entries = mutableListOf<Pair<String, Expr>>()
        if (current.kind != TokenKind.RBRACE) {
            entries += parseMapEntry(depth)
            while (match(TokenKind.COMMA) != null) {
                if (current.kind == TokenKind.RBRACE) break // trailing comma
                entries += parseMapEntry(depth)
            }
        }
        expect(TokenKind.RBRACE, "'}' after map entries")
        return Expr.MapLit(entries, pos = open.pos)
    }

    private fun parseMapEntry(depth: Int): Pair<String, Expr> {
        val key = when (current.kind) {
            TokenKind.IDENT, TokenKind.STRING -> advance().text
            else -> throw ParseException("Expected a map key but found ${describe(current)}", current.pos)
        }
        expect(TokenKind.COLON, "':' after map key '$key'")
        return key to parseExpr(depth + 1)
    }
}
