package dev.rotalexdev.anything.preview.compose

/**
 * Recursive-descent / precedence-climbing parser for the preview subset.
 *
 * Accepted (a superset of what a preview snippet needs, a subset of Kotlin):
 *  - optional `package` / `import` lines and annotations (`@Composable`,
 *    `@Preview`, …) — recorded/skipped, never resolved;
 *  - top-level or nested `fun` declarations (block or `=` expression body,
 *    default parameter values, type annotations skipped);
 *  - `val`/`var`, `by` delegates, assignments and compound assignments;
 *  - `if`/`else`, `when` (subject or subject-less, `else`), `for (x in …)`,
 *    `while`/`do…while`, `return`, `break`, `continue`;
 *  - calls with named/positional arguments and trailing lambdas,
 *    member access (`.`/`?.`), indexing, `!!`, ranges, elvis, `in`/`is`,
 *    named infix calls (`until`, `downTo`, `step`, `to`, …), string
 *    templates, list literals in brackets (leniency);
 *  - lambdas with explicit params, implicit `it`, or no params.
 *
 * Also accepted: `try`/`catch`/`finally`, destructuring declarations
 * (`val (a, b) = …`, `for ((k, v) in map)`) and local `data class`
 * declarations (constructor properties only; the body is skipped).
 *
 * Rejected with a span: objects/interfaces/enums, generics beyond a
 * skipped `<…>` on calls, etc.
 */
public class ComposeParser(private val maxDepth: Int = 200) {
    public fun parse(source: String): Program {
        val tokens = ComposeLexer.tokenize(source)
        return Worker(tokens, maxDepth).parseProgram()
    }

    /** Parses a single expression (used for string-template bodies). */
    internal fun parseExpressionOnly(source: String, span: SourceSpan): Expr {
        val tokens = ComposeLexer.tokenize(source)
        val worker = Worker(tokens, maxDepth)
        val expr = worker.parseExpression()
        if (!worker.atEof()) {
            throw ParseException("unexpected token in string template expression", span)
        }
        return expr
    }

    private class Worker(private val tokens: List<Token>, private val maxDepth: Int) {
        private var pos = 0
        private var depth = 0

        fun atEof(): Boolean = peek().kind == TokenKind.Eof
        private fun peek(ahead: Int = 0): Token = tokens.getOrElse(pos + ahead) { tokens.last() }
        private fun next(): Token = tokens[pos++]
        private fun checkSymbol(s: String): Boolean = peek().isSymbol(s)
        private fun checkIdent(name: String): Boolean = peek().isIdent(name)

        private fun expectSymbol(s: String): Token {
            if (!checkSymbol(s)) fail("expected '$s' but found '${peek()}'")
            return next()
        }

        private fun expectIdent(what: String = "identifier"): Token {
            if (peek().kind != TokenKind.Ident) fail("expected $what but found '${peek()}'")
            return next()
        }

        private fun fail(message: String, span: SourceSpan = peek().span): Nothing = throw ParseException(message, span)

        private inline fun <T> nested(span: SourceSpan, block: () -> T): T {
            if (++depth > maxDepth) {
                depth--
                throw DepthExceededException("parser nesting", maxDepth, span)
            }
            try {
                return block()
            } finally {
                depth--
            }
        }

        // ---------------------------------------------------------------
        // Program / statements
        // ---------------------------------------------------------------

        fun parseProgram(): Program {
            val statements = ArrayList<Stmt>()
            while (!atEof()) {
                when {
                    checkSymbol(";") -> next()
                    checkIdent("package") || checkIdent("import") -> skipDirectiveLine()
                    else -> statements += parseStatement()
                }
            }
            return Program(statements)
        }

        private fun skipDirectiveLine() {
            next() // package / import
            // Consume the dotted path (and `as Alias`, `.*`) up to the newline.
            while (!atEof() && !peek().newlineBefore) next()
        }

        /** Parses `{ stmt* }`; caller has verified the `{`. */
        private fun parseBlock(): List<Stmt> {
            val open = expectSymbol("{")
            return nested(open.span) {
                val body = ArrayList<Stmt>()
                while (!checkSymbol("}") && !atEof()) {
                    if (checkSymbol(";")) {
                        next()
                    } else {
                        body += parseStatement()
                    }
                }
                expectSymbol("}")
                body
            }
        }

        /** A block, or a single statement (`if (x) Text("a")`). */
        private fun parseBody(): List<Stmt> = if (checkSymbol("{")) parseBlock() else listOf(parseStatement())

        private fun parseStatement(): Stmt {
            val annotations = parseAnnotations()
            val isDataClass = checkIdent("data") && peek(1).isIdent("class")
            skipModifiers()
            val token = peek()
            return when {
                checkIdent("fun") -> parseFunDecl(annotations)
                checkIdent("class") -> parseClassDecl(isDataClass)
                checkIdent("val") || checkIdent("var") -> parseValDecl()
                checkIdent("for") -> parseFor()
                checkIdent("while") -> parseWhile(doWhile = false)
                checkIdent("do") -> parseWhile(doWhile = true)
                checkIdent("return") -> {
                    next()
                    // `return@label` — label is irrelevant for a preview.
                    if (checkSymbol("@")) {
                        next()
                        expectIdent("return label")
                    }
                    val value = if (atEof() || checkSymbol("}") || checkSymbol(";") || peek().newlineBefore) {
                        null
                    } else {
                        parseExpression()
                    }
                    ReturnStmt(value, token.span)
                }
                checkIdent("break") -> {
                    next()
                    BreakStmt(token.span)
                }
                checkIdent("continue") -> {
                    next()
                    ContinueStmt(token.span)
                }
                checkIdent("object") ||
                    checkIdent("interface") ||
                    checkIdent("enum") ||
                    checkIdent("typealias") ->
                    fail("'${token.text}' declarations are not supported in previews", token.span)
                else -> {
                    val expr = parseExpression()
                    val assignOp = peek()
                    if (assignOp.kind == TokenKind.Symbol && assignOp.text in ASSIGN_OPS) {
                        next()
                        AssignStmt(expr, assignOp.text, parseExpression(), expr.span)
                    } else {
                        ExprStmt(expr, expr.span)
                    }
                }
            }.also { if (checkSymbol(";")) next() }
        }

        private fun parseAnnotations(): List<String> {
            val names = ArrayList<String>()
            while (checkSymbol("@")) {
                next()
                // `@file:JvmName` style use-site targets.
                var name = expectIdent("annotation name").text
                if (checkSymbol(":")) {
                    next()
                    name = expectIdent("annotation name").text
                }
                while (checkSymbol(".")) {
                    next()
                    name = expectIdent("annotation name").text
                }
                names += name
                if (checkSymbol("(") && !peek().newlineBefore) skipBalanced("(", ")")
                if (checkSymbol("[")) skipBalanced("[", "]")
            }
            return names
        }

        private fun skipModifiers() {
            // Only when a declaration actually follows: `value = 9`
            // (produceState) is an assignment, not a `value class`.
            while (peek().kind == TokenKind.Ident &&
                peek().text in MODIFIERS &&
                peek(1).kind == TokenKind.Ident &&
                (peek(1).text in MODIFIERS || peek(1).text in DECLARATIONS)
            ) {
                next()
            }
        }

        private fun skipBalanced(open: String, close: String) {
            expectSymbol(open)
            var level = 1
            while (!atEof() && level > 0) {
                when {
                    checkSymbol(open) -> level++
                    checkSymbol(close) -> level--
                }
                next()
            }
            if (level > 0) fail("unterminated '$open…$close'")
        }

        private fun parseFunDecl(annotations: List<String>): Stmt {
            val funToken = next() // fun
            if (checkSymbol("<")) skipBalancedAngles()
            // Extension receiver `fun Modifier.foo()` — keep only `foo`.
            var name = expectIdent("function name").text
            while (checkSymbol(".")) {
                next()
                name = expectIdent("function name").text
            }
            expectSymbol("(")
            val params = ArrayList<FunctionParam>()
            while (!checkSymbol(")")) {
                parseAnnotations()
                skipModifiers()
                if (checkIdent("vararg")) next()
                val paramToken = expectIdent("parameter name")
                if (checkSymbol(":")) {
                    next()
                    skipType()
                }
                val default = if (checkSymbol("=")) {
                    next()
                    parseExpression()
                } else {
                    null
                }
                params += FunctionParam(paramToken.text, default, paramToken.span)
                if (checkSymbol(",")) next() else break
            }
            expectSymbol(")")
            if (checkSymbol(":")) {
                next()
                skipType()
            }
            return when {
                checkSymbol("{") -> FunDeclStmt(name, params, parseBlock(), annotations, null, funToken.span)
                checkSymbol("=") -> {
                    next()
                    FunDeclStmt(name, params, emptyList(), annotations, parseExpression(), funToken.span)
                }
                else -> fail("expected function body for '$name'")
            }
        }

        private fun parseValDecl(): Stmt {
            val keyword = next() // val / var
            val mutable = keyword.text == "var"
            if (checkSymbol("(")) {
                // `val (a, b) = pair` — destructuring declaration.
                next()
                val names = ArrayList<String>()
                while (!checkSymbol(")")) {
                    names += expectIdent("destructured name").text
                    if (checkSymbol(":")) {
                        next()
                        skipType()
                    }
                    if (checkSymbol(",")) next() else break
                }
                expectSymbol(")")
                if (names.isEmpty()) fail("destructuring needs at least one name", keyword.span)
                if (!checkSymbol("=")) fail("destructuring declaration needs an initializer", keyword.span)
                next()
                return ValDeclStmt(
                    name = names.first(),
                    mutable = mutable,
                    delegate = null,
                    initializer = parseExpression(),
                    span = keyword.span,
                    destructured = names,
                )
            }
            val name = expectIdent("variable name").text
            if (checkSymbol(":")) {
                next()
                skipType()
            }
            var delegate: Expr? = null
            var initializer: Expr? = null
            when {
                checkIdent("by") -> {
                    next()
                    delegate = parseExpression()
                }
                checkSymbol("=") -> {
                    next()
                    initializer = parseExpression()
                }
            }
            return ValDeclStmt(name, mutable, delegate, initializer, keyword.span)
        }

        private fun parseFor(): Stmt {
            val token = next() // for
            expectSymbol("(")
            var secondVariable: String? = null
            val variable = if (checkSymbol("(")) {
                // `for ((key, value) in map)` — destructured entry.
                next()
                val first = expectIdent("loop variable").text
                expectSymbol(",")
                secondVariable = expectIdent("loop variable").text
                expectSymbol(")")
                first
            } else {
                expectIdent("loop variable").text
            }
            if (!checkIdent("in")) fail("expected 'in' in for loop")
            next()
            val iterable = parseExpression()
            expectSymbol(")")
            return ForStmt(variable, iterable, parseBody(), token.span, secondVariable)
        }

        /**
         * `data class Point(val x: Int, val y: Int = 0)` — only the
         * primary-constructor properties are kept; a class body is
         * parsed (so spans stay honest) but not modelled.
         */
        private fun parseClassDecl(isData: Boolean): Stmt {
            val token = next() // class
            val name = expectIdent("class name").text
            if (checkSymbol("<")) skipBalancedAngles()
            val properties = ArrayList<FunctionParam>()
            if (checkSymbol("(")) {
                next()
                while (!checkSymbol(")")) {
                    parseAnnotations()
                    skipModifiers()
                    if (checkIdent("val") || checkIdent("var")) next()
                    val paramToken = expectIdent("constructor property")
                    if (checkSymbol(":")) {
                        next()
                        skipType()
                    }
                    val default = if (checkSymbol("=")) {
                        next()
                        parseExpression()
                    } else {
                        null
                    }
                    properties += FunctionParam(paramToken.text, default, paramToken.span)
                    if (checkSymbol(",")) next() else break
                }
                expectSymbol(")")
            }
            if (checkSymbol(":")) {
                // Supertype list: skipped, not resolved.
                next()
                skipType()
                if (checkSymbol("(")) skipBalanced("(", ")")
                while (checkSymbol(",")) {
                    next()
                    skipType()
                }
            }
            val hasBody = if (checkSymbol("{")) {
                // Body members are not modelled; skip the balanced block
                // so `companion object` etc. cannot break the parse.
                skipBalanced("{", "}")
                true
            } else {
                false
            }
            return ClassDeclStmt(name, properties, isData, hasBody, token.span)
        }

        private fun parseWhile(doWhile: Boolean): Stmt {
            val token = next() // while / do
            return if (doWhile) {
                val body = parseBody()
                if (!checkIdent("while")) fail("expected 'while' after do block")
                next()
                expectSymbol("(")
                val condition = parseExpression()
                expectSymbol(")")
                WhileStmt(condition, body, doWhile = true, token.span)
            } else {
                expectSymbol("(")
                val condition = parseExpression()
                expectSymbol(")")
                WhileStmt(condition, parseBody(), doWhile = false, token.span)
            }
        }

        /** Skips a type annotation: `Int`, `List<String>?`, `(Int) -> Unit`, … */
        private fun skipType() {
            when {
                checkSymbol("(") -> {
                    skipBalanced("(", ")")
                    if (checkSymbol("->")) {
                        next()
                        skipType()
                    }
                }
                peek().kind == TokenKind.Ident -> {
                    next()
                    while (checkSymbol(".")) {
                        next()
                        expectIdent("type name")
                    }
                    if (checkSymbol("<")) skipBalancedAngles()
                }
                else -> fail("expected a type")
            }
            if (checkSymbol("?")) next()
        }

        private fun skipBalancedAngles() {
            expectSymbol("<")
            var level = 1
            while (!atEof() && level > 0) {
                when {
                    checkSymbol("<") -> level++
                    checkSymbol(">") -> level--
                    checkSymbol(">>") -> level -= 2
                }
                next()
            }
            if (level > 0) fail("unterminated type arguments")
        }

        // ---------------------------------------------------------------
        // Expressions (precedence climbing)
        // ---------------------------------------------------------------

        fun parseExpression(): Expr = parseBinary(minPrecedence = 0)

        private fun parseBinary(minPrecedence: Int): Expr {
            var left = parseUnary()
            while (true) {
                if (checkSymbol("!") &&
                    peek(1).kind == TokenKind.Ident &&
                    (peek(1).text == "in" || peek(1).text == "is") &&
                    !peek(1).newlineBefore
                ) {
                    val bang = next()
                    val keyword = next()
                    val right = parseBinary(6)
                    left = BinaryExpr(
                        if (keyword.text == "in") BinaryOp.NotIn else BinaryOp.NotIs,
                        null,
                        left,
                        right,
                        bang.span,
                    )
                    continue
                }
                val op = peekBinaryOp() ?: return left
                if (op.precedence < minPrecedence) return left
                val opToken = next()
                val right = parseBinary(op.precedence + 1)
                left = BinaryExpr(op.op, op.infixName, left, right, opToken.span)
            }
        }

        private class OpInfo(val op: BinaryOp, val precedence: Int, val infixName: String? = null)

        private fun peekBinaryOp(): OpInfo? {
            val token = peek()
            if (token.kind == TokenKind.Symbol) {
                return when (token.text) {
                    "?:" -> OpInfo(BinaryOp.Elvis, 1)
                    "||" -> OpInfo(BinaryOp.Or, 2)
                    "&&" -> OpInfo(BinaryOp.And, 3)
                    "==" -> OpInfo(BinaryOp.Eq, 4)
                    "!=" -> OpInfo(BinaryOp.NotEq, 4)
                    "<" -> OpInfo(BinaryOp.Lt, 5)
                    ">" -> OpInfo(BinaryOp.Gt, 5)
                    "<=" -> OpInfo(BinaryOp.LtEq, 5)
                    ">=" -> OpInfo(BinaryOp.GtEq, 5)
                    ".." -> OpInfo(BinaryOp.RangeTo, 6)
                    "..<" -> OpInfo(BinaryOp.RangeUntil, 6)
                    "+" -> OpInfo(BinaryOp.Add, 7)
                    "-" -> OpInfo(BinaryOp.Sub, 7)
                    "*" -> OpInfo(BinaryOp.Mul, 8)
                    "/" -> OpInfo(BinaryOp.Div, 8)
                    "%" -> OpInfo(BinaryOp.Mod, 8)
                    else -> null
                }
            }
            if (token.kind == TokenKind.Ident && !token.newlineBefore) {
                return when (token.text) {
                    "in" -> OpInfo(BinaryOp.In, 5)
                    "is" -> OpInfo(BinaryOp.Is, 5)
                    "until", "downTo", "step", "to", "shl", "shr", "and", "or", "xor" ->
                        OpInfo(BinaryOp.Infix, 6, token.text)
                    else -> null
                }
            }
            // `!in` / `!is` arrive as two tokens.
            if (token.isSymbol("!") && peek(1).kind == TokenKind.Ident && !peek(1).newlineBefore) {
                // Handled in parseBinary via a synthetic path below.
                return null
            }
            return null
        }

        private fun parseUnary(): Expr {
            val token = peek()
            if (token.kind == TokenKind.Symbol && token.text in setOf("-", "+", "!", "++", "--")) {
                next()
                return UnaryExpr(token.text, parseUnary(), postfix = false, token.span)
            }
            var expr = parsePostfix(parsePrimary())
            while (checkSymbol("++") || checkSymbol("--")) {
                val op = next()
                expr = UnaryExpr(op.text, expr, postfix = true, op.span)
            }
            return expr
        }

        /** Member access, calls, indexing — the chain after a primary. */
        private fun parsePostfix(initial: Expr): Expr {
            var expr = initial
            while (true) {
                val token = peek()
                expr = when {
                    token.isSymbol(".") || token.isSymbol("?.") -> {
                        next()
                        val member = expectIdent("member name")
                        MemberExpr(expr, member.text, safe = token.text == "?.", member.span)
                    }
                    token.isSymbol("::") -> {
                        // Callable reference `::foo` / `Foo::bar` — keep the name.
                        next()
                        val member = expectIdent("reference name")
                        MemberExpr(expr, member.text, safe = false, member.span)
                    }
                    token.isSymbol("!!") -> {
                        next()
                        UnaryExpr("!!", expr, postfix = true, token.span)
                    }
                    token.isSymbol("(") && !token.newlineBefore -> parseCall(expr)
                    token.isSymbol("[") && !token.newlineBefore -> {
                        next()
                        val index = parseExpression()
                        expectSymbol("]")
                        IndexExpr(expr, index, token.span)
                    }
                    (token.isSymbol("{") && expr is NameExpr) ||
                        (token.isSymbol("{") && expr is MemberExpr) ||
                        (token.isSymbol("{") && expr is CallExpr) -> {
                        // Trailing lambda without parentheses: `Column { … }`.
                        val lambda = parseLambda()
                        if (expr is CallExpr) {
                            expr.copy(trailingLambda = lambda)
                        } else {
                            CallExpr(expr, emptyList(), lambda, expr.span)
                        }
                    }
                    else -> return expr
                }
            }
        }

        private fun parseCall(callee: Expr): Expr {
            val open = expectSymbol("(")
            return nested(open.span) {
                val args = ArrayList<Argument>()
                while (!checkSymbol(")")) {
                    val argSpan = peek().span
                    // Named argument: `name = expr` (but not `name == expr`).
                    val named = if (peek().kind == TokenKind.Ident && peek(1).isSymbol("=")) {
                        val name = next().text
                        next() // =
                        name
                    } else {
                        null
                    }
                    if (checkSymbol("*")) next() // spread — flattened by evaluator leniency
                    args += Argument(named, parseExpression(), argSpan)
                    if (checkSymbol(",")) next() else break
                }
                expectSymbol(")")
                var call = CallExpr(callee, args, null, callee.span)
                if (checkSymbol("{")) {
                    call = call.copy(trailingLambda = parseLambda())
                }
                call
            }
        }

        private fun parseLambda(): LambdaExpr {
            val open = expectSymbol("{")
            return nested(open.span) {
                val params = tryParseLambdaParams()
                val body = ArrayList<Stmt>()
                while (!checkSymbol("}") && !atEof()) {
                    if (checkSymbol(";")) next() else body += parseStatement()
                }
                expectSymbol("}")
                LambdaExpr(
                    params = params ?: emptyList(),
                    implicitIt = params == null,
                    body = body,
                    span = open.span,
                )
            }
        }

        /**
         * Tentatively reads `a, b ->` / `a: Int ->` / `(a, b) ->`.
         * Returns null (rewinding) when there is no `->`, meaning the
         * lambda uses implicit `it` or no parameter.
         */
        private fun tryParseLambdaParams(): List<String>? {
            val save = pos
            val names = ArrayList<String>()
            if (checkSymbol("(")) {
                next()
                while (!checkSymbol(")")) {
                    if (peek().kind != TokenKind.Ident) {
                        pos = save
                        return null
                    }
                    names += next().text
                    if (checkSymbol(":")) {
                        next()
                        skipType()
                    }
                    if (checkSymbol(",")) next() else break
                }
                if (!checkSymbol(")")) {
                    pos = save
                    return null
                }
                next()
            } else {
                if (peek().kind != TokenKind.Ident) return null
                // A lone identifier followed by `->` is a parameter; anything
                // else (`Text(…)`, `x + 1`) is a body statement.
                var look = pos
                while (true) {
                    if (tokens.getOrElse(look) { tokens.last() }.kind != TokenKind.Ident) return null
                    look++
                    if (tokens.getOrElse(look) { tokens.last() }.isSymbol(":")) {
                        // typed param — fall through to the real parse below
                        break
                    }
                    if (tokens.getOrElse(look) { tokens.last() }.isSymbol(",")) {
                        look++
                        continue
                    }
                    break
                }
                if (!tokens.getOrElse(look) { tokens.last() }.isSymbol("->") &&
                    !tokens.getOrElse(look) { tokens.last() }.isSymbol(":")
                ) {
                    return null
                }
                while (true) {
                    if (peek().kind != TokenKind.Ident) {
                        pos = save
                        return null
                    }
                    names += next().text
                    if (checkSymbol(":")) {
                        next()
                        skipType()
                    }
                    if (checkSymbol(",")) next() else break
                }
            }
            if (!checkSymbol("->")) {
                pos = save
                return null
            }
            next() // ->
            return names
        }

        private fun parsePrimary(): Expr {
            val token = peek()
            return when {
                token.kind == TokenKind.Number -> {
                    next()
                    LiteralExpr(LiteralValue.Num(token.numberValue, token.isInteger), token.span)
                }
                token.kind == TokenKind.String -> {
                    next()
                    stringExpr(token)
                }
                token.isIdent("true") || token.isIdent("false") -> {
                    next()
                    LiteralExpr(LiteralValue.Bool(token.text == "true"), token.span)
                }
                token.isIdent("null") -> {
                    next()
                    LiteralExpr(LiteralValue.Null, token.span)
                }
                token.isIdent("if") -> parseIf()
                token.isIdent("when") -> parseWhen()
                token.isIdent("try") -> parseTry()
                token.isSymbol("(") -> {
                    next()
                    if (checkSymbol(")")) {
                        next()
                        LiteralExpr(LiteralValue.UnitLit, token.span)
                    } else {
                        val inner = nested(token.span) { parseExpression() }
                        expectSymbol(")")
                        inner
                    }
                }
                token.isSymbol("{") -> parseLambda()
                token.isSymbol("[") -> {
                    next()
                    val elements = ArrayList<Expr>()
                    while (!checkSymbol("]")) {
                        elements += parseExpression()
                        if (checkSymbol(",")) next() else break
                    }
                    expectSymbol("]")
                    ListExpr(elements, token.span)
                }
                token.isSymbol("::") -> {
                    next()
                    val name = expectIdent("reference name")
                    NameExpr(name.text, name.span)
                }
                token.kind == TokenKind.Ident -> {
                    next()
                    // Generic call `foo<String>(…)` — skip the type arguments.
                    if (checkSymbol("<") && looksLikeTypeArguments()) skipBalancedAngles()
                    NameExpr(token.text, token.span)
                }
                else -> fail("unexpected token '$token'", token.span)
            }
        }

        /** `<…>(` or `<…>{` ahead, with no newline/`=` inside — then it is generics. */
        private fun looksLikeTypeArguments(): Boolean {
            var look = pos
            var level = 0
            while (look < tokens.size) {
                val t = tokens[look]
                when {
                    t.isSymbol("<") -> level++
                    t.isSymbol(">") -> {
                        level--
                        if (level == 0) {
                            val after = tokens.getOrElse(look + 1) { tokens.last() }
                            return after.isSymbol("(") || after.isSymbol("{")
                        }
                    }
                    t.kind == TokenKind.Eof || t.isSymbol("=") || t.isSymbol(";") -> return false
                }
                look++
            }
            return false
        }

        private fun stringExpr(token: Token): Expr {
            if (token.stringParts.all { it is StringPart.Text }) {
                val joined = token.stringParts.joinToString("") { (it as StringPart.Text).value }
                return LiteralExpr(LiteralValue.Str(joined), token.span)
            }
            val parts = token.stringParts.map { part ->
                when (part) {
                    is StringPart.Text -> TemplatePart.Text(part.value)
                    is StringPart.NameRef ->
                        TemplatePart.Embedded(NameExpr(part.name, part.span))
                    is StringPart.ExprSource ->
                        TemplatePart.Embedded(ComposeParser(maxDepth).parseExpressionOnly(part.source, part.span))
                }
            }
            return TemplateExpr(parts, token.span)
        }

        private fun parseIf(): Expr {
            val token = next() // if
            expectSymbol("(")
            val condition = parseExpression()
            expectSymbol(")")
            val thenBody = parseBody()
            val elseBody = if (checkIdent("else")) {
                next()
                if (checkIdent("if")) listOf(ExprStmt(parseIf(), peek().span)) else parseBody()
            } else {
                null
            }
            return IfExpr(condition, thenBody, elseBody, token.span)
        }

        private fun parseWhen(): Expr {
            val token = next() // when
            val subject = if (checkSymbol("(")) {
                next()
                // `when (val x = …)` — keep just the initializer.
                if (checkIdent("val") || checkIdent("var")) {
                    next()
                    expectIdent("subject name")
                    if (checkSymbol(":")) {
                        next()
                        skipType()
                    }
                    if (checkSymbol("=")) next()
                }
                val expr = parseExpression()
                expectSymbol(")")
                expr
            } else {
                null
            }
            expectSymbol("{")
            val branches = ArrayList<WhenBranch>()
            while (!checkSymbol("}") && !atEof()) {
                if (checkSymbol(";")) {
                    next()
                    continue
                }
                val branchSpan = peek().span
                val conditions: List<Expr>? = if (checkIdent("else")) {
                    next()
                    null
                } else {
                    val list = ArrayList<Expr>()
                    while (true) {
                        // `in 1..3` / `is String` branch heads.
                        when {
                            checkIdent("in") -> {
                                val inToken = next()
                                list += BinaryExpr(
                                    BinaryOp.In,
                                    null,
                                    NameExpr(WHEN_SUBJECT, inToken.span),
                                    parseExpression(),
                                    inToken.span,
                                )
                            }
                            checkIdent("is") -> {
                                val isToken = next()
                                val typeName = expectIdent("type name").text
                                list += BinaryExpr(
                                    BinaryOp.Is,
                                    null,
                                    NameExpr(WHEN_SUBJECT, isToken.span),
                                    NameExpr(typeName, isToken.span),
                                    isToken.span,
                                )
                            }
                            else -> list += parseExpression()
                        }
                        if (checkSymbol(",")) next() else break
                    }
                    list
                }
                expectSymbol("->")
                val body = if (checkSymbol("{")) parseBlock() else listOf(parseStatement())
                branches += WhenBranch(conditions, body, branchSpan)
            }
            expectSymbol("}")
            return WhenExpr(subject, branches, token.span)
        }

        private fun parseTry(): Expr {
            val token = next() // try
            val body = parseBody()
            val catches = ArrayList<CatchClause>()
            while (checkIdent("catch")) {
                val catchToken = next()
                expectSymbol("(")
                val name = expectIdent("exception name").text
                if (checkSymbol(":")) {
                    next()
                    skipType()
                }
                expectSymbol(")")
                catches += CatchClause(name, parseBody(), catchToken.span)
            }
            val finallyBody = if (checkIdent("finally")) {
                next()
                parseBody()
            } else {
                null
            }
            if (catches.isEmpty() && finallyBody == null) {
                fail("try needs a catch or finally block", token.span)
            }
            return TryExpr(body, catches, finallyBody, token.span)
        }

        companion object {
            /** Synthetic name the evaluator binds the `when` subject to. */
            const val WHEN_SUBJECT: String = "\$whenSubject"
            private val ASSIGN_OPS = setOf("=", "+=", "-=", "*=", "/=", "%=")
            private val MODIFIERS = setOf(
                "private", "public", "internal", "protected", "override", "open",
                "final", "abstract", "suspend", "inline", "noinline", "crossinline",
                "lateinit", "const", "operator", "infix", "tailrec", "external",
                "data", "sealed", "inner", "value", "reified", "out", "in",
            )
            private val DECLARATIONS = setOf(
                "fun",
                "val",
                "var",
                "class",
                "object",
                "interface",
                "enum",
                "typealias",
            )
        }
    }
}

/** Convenience: parse [source] into a [Program] with default limits. */
public fun parseComposeSource(source: String): Program = ComposeParser().parse(source)
