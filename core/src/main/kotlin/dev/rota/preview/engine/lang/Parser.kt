package dev.rota.preview.engine.lang

/**
 * Recursive-descent parser for the bounded Kotlin dialect, with Pratt
 * precedence for expressions. Newlines terminate statements except where
 * Kotlin allows continuation (after operators, dots, commas, open
 * brackets); that rule is implemented by [skipNewlines] call sites rather
 * than a separate semicolon-inference pass.
 */
public class LangParser(
    internal val tokens: List<Token>,
    internal val file: String,
) {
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

    // -- expressions -------------------------------------------------------

    public fun parseExpression(): Expr = parseElvis()

    private fun parseElvis(): Expr {
        var left = parseOr()
        while (peek().isSymbol("?:")) {
            val span = advance().span
            skipNewlines()
            left = BinaryExpr(BinaryOp.ELVIS, left, parseOr(), span = span)
        }
        return left
    }

    private fun parseOr(): Expr {
        var left = parseAnd()
        while (peek().isSymbol("||")) {
            val span = advance().span
            skipNewlines()
            left = BinaryExpr(BinaryOp.OR, left, parseAnd(), span = span)
        }
        return left
    }

    private fun parseAnd(): Expr {
        var left = parseEquality()
        while (peek().isSymbol("&&")) {
            val span = advance().span
            skipNewlines()
            left = BinaryExpr(BinaryOp.AND, left, parseEquality(), span = span)
        }
        return left
    }

    private fun parseEquality(): Expr {
        var left = parseComparison()
        while (true) {
            val op = when (peek().text) {
                "==" -> BinaryOp.EQ
                "!=" -> BinaryOp.NEQ
                "===" -> BinaryOp.REF_EQ
                "!==" -> BinaryOp.REF_NEQ
                else -> return left
            }
            if (peek().kind != TokenKind.SYMBOL) return left
            val span = advance().span
            skipNewlines()
            left = BinaryExpr(op, left, parseComparison(), span = span)
        }
    }

    private fun parseComparison(): Expr {
        var left = parseInfix()
        while (true) {
            val token = peek()
            val op = when {
                token.isSymbol("<") -> BinaryOp.LT
                token.isSymbol(">") -> BinaryOp.GT
                token.isSymbol("<=") -> BinaryOp.LE
                token.isSymbol(">=") -> BinaryOp.GE
                token.isKeyword("in") -> BinaryOp.IN
                token.isKeyword("is") -> BinaryOp.IS
                token.isSymbol("!") && peekAt(1).isKeyword("in") -> BinaryOp.NOT_IN
                token.isSymbol("!") && peekAt(1).isKeyword("is") -> BinaryOp.NOT_IS
                else -> return left
            }
            val span = token.span
            advance()
            if (op == BinaryOp.NOT_IN || op == BinaryOp.NOT_IS) advance()
            skipNewlines()
            left = if (op == BinaryOp.IS || op == BinaryOp.NOT_IS) {
                BinaryExpr(op, left, left, rightType = parseType(), span = span)
            } else {
                BinaryExpr(op, left, parseInfix(), span = span)
            }
        }
    }

    /** Named infix calls (`a to b`, `1 until 10`) bind like comparisons. */
    private fun parseInfix(): Expr {
        var left = parseRange()
        while (peek().kind == TokenKind.IDENT && peekAt(1).startsExpression()) {
            val name = advance()
            skipNewlines()
            val arg = parseRange()
            left = CallExpr(
                MemberExpr(left, name.text, safe = false, span = name.span),
                listOf(CallArg(null, arg)),
                span = name.span,
            )
        }
        return left
    }

    private fun parseRange(): Expr {
        var left = parseAdditive()
        while (peek().isSymbol("..") || peek().isSymbol("..<")) {
            val token = advance()
            skipNewlines()
            val op = if (token.text == "..") BinaryOp.RANGE else BinaryOp.RANGE_UNTIL
            left = BinaryExpr(op, left, parseAdditive(), span = token.span)
        }
        return left
    }

    private fun parseAdditive(): Expr {
        var left = parseMultiplicative()
        while (peek().isSymbol("+") || peek().isSymbol("-")) {
            val token = advance()
            skipNewlines()
            val op = if (token.text == "+") BinaryOp.PLUS else BinaryOp.MINUS
            left = BinaryExpr(op, left, parseMultiplicative(), span = token.span)
        }
        return left
    }

    private fun parseMultiplicative(): Expr {
        var left = parseAs()
        while (peek().isSymbol("*") || peek().isSymbol("/") || peek().isSymbol("%")) {
            val token = advance()
            skipNewlines()
            val op = when (token.text) {
                "*" -> BinaryOp.TIMES
                "/" -> BinaryOp.DIV
                else -> BinaryOp.REM
            }
            left = BinaryExpr(op, left, parseAs(), span = token.span)
        }
        return left
    }

    private fun parseAs(): Expr {
        var left = parseUnary()
        while (peek().isKeyword("as")) {
            val span = advance().span
            val safe = matchSymbol("?")
            val op = if (safe) BinaryOp.AS_SAFE else BinaryOp.AS
            left = BinaryExpr(op, left, left, rightType = parseType(), span = span)
        }
        return left
    }

    private fun parseUnary(): Expr {
        val token = peek()
        val op = when {
            token.isSymbol("-") -> UnaryOp.NEG
            token.isSymbol("+") -> UnaryOp.POS
            token.isSymbol("!") -> UnaryOp.NOT
            token.isSymbol("++") -> UnaryOp.PRE_INC
            token.isSymbol("--") -> UnaryOp.PRE_DEC
            else -> return parsePostfix()
        }
        advance()
        return UnaryExpr(op, parseUnary(), token.span)
    }

    internal fun parsePostfix(): Expr {
        var expr = parsePrimary()
        while (true) {
            expr = when {
                peek().isSymbol("!!") -> {
                    val span = advance().span
                    UnaryExpr(UnaryOp.NOT_NULL, expr, span)
                }
                peek().isSymbol("++") -> UnaryExpr(UnaryOp.POST_INC, expr, advance().span)
                peek().isSymbol("--") -> UnaryExpr(UnaryOp.POST_DEC, expr, advance().span)
                peek().isSymbol(".") || peek().isSymbol("?.") -> parseMemberAccess(expr)
                peek().isSymbol("(") -> parseCallArgs(expr, safe = false)
                peek().isSymbol("[") -> parseIndex(expr)
                peek().isSymbol("{") -> parseTrailingLambdaCall(expr)
                peek().isSymbol("<") && looksLikeTypeArgs() -> parseGenericCall(expr)
                else -> return expr
            }
        }
    }

    private fun parseMemberAccess(receiver: Expr): Expr {
        val safe = peek().isSymbol("?.")
        val span = advance().span
        skipNewlines()
        if (peek().isSymbol("(")) return parseCallArgs(receiver, safe = safe)
        if (peek().isSymbol("[")) return parseIndex(receiver)
        val name = expectIdentOrKeyword()
        val member = MemberExpr(receiver, name, safe, span)
        return if (peek().isSymbol("(")) parseCallArgs(member, safe = safe) else member
    }

    private fun parseIndex(receiver: Expr): Expr {
        val span = expectSymbol("[").span
        skipNewlines()
        val indices = mutableListOf(parseExpression())
        while (matchSymbol(",")) {
            skipNewlines()
            indices += parseExpression()
        }
        skipNewlines()
        expectSymbol("]")
        return IndexExpr(receiver, indices, span)
    }

    private fun parseTrailingLambdaCall(callee: Expr): Expr {
        val lambda = parseLambda()
        return when (callee) {
            is CallExpr -> callee.copy(args = callee.args + CallArg(null, lambda))
            else -> CallExpr(callee, listOf(CallArg(null, lambda)), span = lambda.span)
        }
    }

    /** Heuristic: `<` starts type arguments only if a call follows the `>`. */
    private fun looksLikeTypeArgs(): Boolean {
        var depth = 0
        var i = index
        while (i < tokens.size && i < index + 40) {
            val token = tokens[i]
            when {
                token.isSymbol("<") -> depth++
                token.isSymbol(">") -> {
                    depth--
                    if (depth == 0) {
                        val next = tokens.getOrNull(i + 1)
                        return next != null && (next.isSymbol("(") || next.isSymbol("{"))
                    }
                }
                token.kind == TokenKind.NEWLINE || token.isSymbol(";") -> return false
            }
            i++
        }
        return false
    }

    private fun parseGenericCall(callee: Expr): Expr {
        val typeArgs = parseTypeArguments()
        val call = when {
            peek().isSymbol("(") -> parseCallArgs(callee, safe = false)
            peek().isSymbol("{") -> parseTrailingLambdaCall(callee)
            else -> fail("expected call after type arguments")
        }
        return (call as CallExpr).copy(typeArgs = typeArgs)
    }

    internal fun parseCallArgs(callee: Expr, safe: Boolean): Expr {
        val span = expectSymbol("(").span
        skipNewlines()
        val args = mutableListOf<CallArg>()
        if (!peek().isSymbol(")")) {
            while (true) {
                args += parseCallArg()
                skipNewlines()
                if (!matchSymbol(",")) break
                skipNewlines()
                if (peek().isSymbol(")")) break
            }
        }
        skipNewlines()
        expectSymbol(")")
        var call = CallExpr(callee, args, safe = safe, span = span)
        if (peek().isSymbol("{")) {
            val lambda = parseLambda()
            call = call.copy(args = call.args + CallArg(null, lambda))
        }
        return call
    }

    private fun parseCallArg(): CallArg {
        val spread = matchSymbol("*")
        if (peek().kind == TokenKind.IDENT && peekAt(1).isSymbol("=")) {
            val name = advance().text
            advance()
            skipNewlines()
            return CallArg(name, parseExpression(), spread)
        }
        return CallArg(null, parseExpression(), spread)
    }

    internal fun parseLambda(): LambdaExpr {
        val span = expectSymbol("{").span
        val params = tryParseLambdaParams()
        val body = parseBlockBody()
        expectSymbol("}")
        return LambdaExpr(params, body, span)
    }

    /** `{ a, b -> ... }` vs a block; speculative with backtracking. */
    private fun tryParseLambdaParams(): List<Param>? {
        val saved = index
        skipNewlines()
        if (peek().isSymbol("->")) {
            advance()
            return emptyList()
        }
        val params = mutableListOf<Param>()
        while (true) {
            when {
                peek().isSymbol("(") -> params += parseDestructuringParam()
                peek().kind == TokenKind.IDENT -> params += parseSimpleLambdaParam()
                else -> {
                    index = saved
                    return null
                }
            }
            skipNewlines()
            when {
                matchSymbol(",") -> skipNewlines()
                peek().isSymbol("->") -> {
                    advance()
                    return params
                }
                else -> {
                    index = saved
                    return null
                }
            }
        }
    }

    private fun parseDestructuringParam(): Param {
        val span = expectSymbol("(").span
        val names = mutableListOf(expectIdent())
        while (matchSymbol(",")) names += expectIdent()
        expectSymbol(")")
        return Param(names.joinToString(","), null, null, span = span)
    }

    private fun parseSimpleLambdaParam(): Param {
        val token = advance()
        val type = if (matchSymbol(":")) parseType() else null
        return Param(token.text, type, null, span = token.span)
    }

    private fun parsePrimary(): Expr {
        val token = peek()
        return when (token.kind) {
            TokenKind.INT -> {
                advance()
                IntLit(token.text.toLongOrNull() ?: fail("integer literal out of range"), false, token.span)
            }
            TokenKind.LONG -> {
                advance()
                IntLit(token.text.toLongOrNull() ?: fail("long literal out of range"), true, token.span)
            }
            TokenKind.DOUBLE -> {
                advance()
                DoubleLit(token.text.toDouble(), false, token.span)
            }
            TokenKind.FLOAT -> {
                advance()
                DoubleLit(token.text.toDouble(), true, token.span)
            }
            TokenKind.CHAR -> {
                advance()
                CharLit(token.text.first(), token.span)
            }
            TokenKind.STRING -> {
                advance()
                stringTemplate(token)
            }
            TokenKind.KEYWORD -> parseKeywordPrimary()
            TokenKind.IDENT -> parseIdentPrimary()
            TokenKind.SYMBOL -> parseSymbolPrimary()
            else -> fail("expected expression")
        }
    }

    private fun stringTemplate(token: Token): Expr {
        val segments = token.parts.map { part ->
            when (part) {
                is StringPart.Text -> TemplateSegment.Text(part.value)
                is StringPart.Ref -> TemplateSegment.Embedded(NameExpr(part.name, token.span))
                is StringPart.Embedded -> TemplateSegment.Embedded(parseEmbedded(part.source, token.span))
            }
        }
        return StringTemplate(segments, token.span)
    }

    private fun parseEmbedded(source: String, span: LangSpan): Expr {
        val sub = LangParser(LangLexer(source, file).tokenize(), file)
        sub.skipNewlines()
        val expr = sub.parseExpression()
        sub.skipNewlines()
        if (!sub.atEof()) throw LangParseException("trailing tokens in template expression", span)
        return expr
    }

    private fun parseKeywordPrimary(): Expr {
        val token = peek()
        return when (token.text) {
            "true" -> {
                advance()
                BoolLit(true, token.span)
            }
            "false" -> {
                advance()
                BoolLit(false, token.span)
            }
            "null" -> {
                advance()
                NullLit(token.span)
            }
            "this" -> {
                advance()
                ThisExpr(parseLabelSuffix(), token.span)
            }
            "super" -> {
                advance()
                if (peek().isSymbol("<")) parseTypeArguments()
                SuperExpr(token.span)
            }
            "if" -> parseIf()
            "when" -> parseWhen()
            "try" -> parseTry()
            "throw" -> {
                advance()
                ThrowExpr(parseExpression(), token.span)
            }
            "return" -> parseReturn()
            "break" -> {
                advance()
                BreakExpr(parseLabelSuffix(), token.span)
            }
            "continue" -> {
                advance()
                ContinueExpr(parseLabelSuffix(), token.span)
            }
            "object" -> parseObjectExpr()
            "for", "while", "do" -> parseLoopAsExpr()
            else -> fail("unexpected keyword '${token.text}' in expression")
        }
    }

    private fun parseLabelSuffix(): String? {
        if (!matchSymbol("@")) return null
        return expectIdent()
    }

    private fun parseReturn(): Expr {
        val span = advance().span
        val label = parseLabelSuffix()
        val next = peek()
        val hasValue = next.kind != TokenKind.NEWLINE && !next.isSymbol("}") &&
            !next.isSymbol(";") && next.kind != TokenKind.EOF
        return ReturnExpr(label, if (hasValue) parseExpression() else null, span)
    }

    private fun parseIdentPrimary(): Expr {
        val token = advance()
        if (peek().isSymbol("::")) {
            advance()
            if (peek().isIdentText("class")) {
                advance()
                return ClassRefExpr(TypeRef(token.text), token.span)
            }
            return CallableRefExpr(null, expectIdentOrKeyword(), token.span)
        }
        return NameExpr(token.text, token.span)
    }

    private fun parseSymbolPrimary(): Expr {
        val token = peek()
        return when {
            token.isSymbol("(") -> {
                advance()
                skipNewlines()
                val inner = parseExpression()
                skipNewlines()
                expectSymbol(")")
                inner
            }
            token.isSymbol("{") -> parseLambda()
            token.isSymbol("::") -> {
                advance()
                CallableRefExpr(null, expectIdentOrKeyword(), token.span)
            }
            else -> fail("expected expression")
        }
    }

    internal fun parseIf(): Expr {
        val span = advance().span
        expectSymbol("(")
        skipNewlines()
        val condition = parseExpression()
        skipNewlines()
        expectSymbol(")")
        skipNewlines()
        val thenBranch = parseBranchBody()
        val saved = index
        skipNewlines()
        val elseBranch = if (matchKeyword("else")) {
            skipNewlines()
            parseBranchBody()
        } else {
            index = saved
            null
        }
        return IfExpr(condition, thenBranch, elseBranch, span)
    }

    /** A branch is a block or a single statement. */
    internal fun parseBranchBody(): List<Stmt> {
        if (peek().isSymbol("{")) {
            advance()
            val body = parseBlockBody()
            expectSymbol("}")
            return body
        }
        return listOf(parseStatement())
    }

    internal fun parseWhen(): Expr {
        val span = advance().span
        var subject: Expr? = null
        var subjectName: String? = null
        if (matchSymbol("(")) {
            skipNewlines()
            if (peek().isKeyword("val") || peek().isKeyword("var")) {
                advance()
                subjectName = expectIdent()
                expectSymbol("=")
            }
            subject = parseExpression()
            skipNewlines()
            expectSymbol(")")
        }
        skipNewlines()
        expectSymbol("{")
        val branches = mutableListOf<WhenBranch>()
        while (true) {
            skipNewlines()
            if (matchSymbol("}")) break
            branches += parseWhenBranch()
        }
        return WhenExpr(subject, subjectName, branches, span)
    }

    private fun parseWhenBranch(): WhenBranch {
        if (peek().isIdentText("else")) {
            advance()
            expectSymbol("->")
            skipNewlines()
            return WhenBranch(null, parseBranchBody())
        }
        val conditions = mutableListOf<WhenCondition>()
        while (true) {
            conditions += parseWhenCondition()
            if (!matchSymbol(",")) break
            skipNewlines()
        }
        expectSymbol("->")
        skipNewlines()
        return WhenBranch(conditions, parseBranchBody())
    }

    private fun parseWhenCondition(): WhenCondition = when {
        peek().isKeyword("is") -> {
            advance()
            WhenCondition.Is(parseType(), negated = false)
        }
        peek().isSymbol("!") && peekAt(1).isKeyword("is") -> {
            advance()
            advance()
            WhenCondition.Is(parseType(), negated = true)
        }
        peek().isKeyword("in") -> {
            advance()
            WhenCondition.In(parseExpression(), negated = false)
        }
        peek().isSymbol("!") && peekAt(1).isKeyword("in") -> {
            advance()
            advance()
            WhenCondition.In(parseExpression(), negated = true)
        }
        else -> WhenCondition.Equals(parseExpression())
    }

    internal fun parseTry(): Expr {
        val span = advance().span
        skipNewlines()
        val body = parseBranchBody()
        val catches = mutableListOf<CatchClause>()
        while (true) {
            val saved = index
            skipNewlines()
            if (!peek().isIdentText("catch")) {
                index = saved
                break
            }
            advance()
            expectSymbol("(")
            val name = expectIdent()
            expectSymbol(":")
            val type = parseType()
            expectSymbol(")")
            skipNewlines()
            catches += CatchClause(name, type, parseBranchBody())
        }
        val saved = index
        skipNewlines()
        val finallyBody = if (peek().isIdentText("finally")) {
            advance()
            skipNewlines()
            parseBranchBody()
        } else {
            index = saved
            null
        }
        return TryExpr(body, catches, finallyBody, span)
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
