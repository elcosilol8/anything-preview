package dev.rotalexdev.anything.preview.engine.lang

/**
 * Declaration and statement parsing: classes, objects, enums, interfaces,
 * functions (incl. extensions and operators), properties with accessors
 * and delegates, destructuring, loops with labels, annotations (skipped
 * syntactically), and the type grammar with generics and function types.
 */

internal val MODIFIER_WORDS: Set<String> = setOf(
    "public", "private", "protected", "internal", "open", "final", "abstract",
    "override", "lateinit", "data", "sealed", "inner", "value", "annotation",
    "enum", "companion", "const", "operator", "infix", "inline", "noinline",
    "crossinline", "reified", "suspend", "tailrec", "external", "expect",
    "actual", "vararg",
)

internal fun LangParser.parseTopLevelDecl(): MemberDecl {
    val modifiers = parseModifiersAndAnnotations()
    return when {
        peek().isKeyword("class") || peek().isKeyword("interface") -> parseClassDecl(modifiers)
        peek().isKeyword("object") -> parseObjectDecl(modifiers)
        peek().isKeyword("fun") -> parseFunDecl(modifiers)
        peek().isKeyword("val") || peek().isKeyword("var") -> parsePropertyDecl(modifiers)
        peek().isKeyword("typealias") -> parseTypealias()
        else -> fail("expected declaration")
    }
}

private fun LangParser.parseTypealias(): MemberDecl {
    val span = advance().span
    val name = expectIdent()
    if (peek().isSymbol("<")) parseTypeParams()
    expectSymbol("=")
    val target = parseType()
    return PropertyDecl(
        name = "typealias:$name",
        mutable = false,
        type = target,
        receiver = null,
        initializer = null,
        delegate = null,
        getter = null,
        getterExpr = null,
        setter = null,
        setterParam = null,
        modifiers = setOf("typealias"),
        span = span,
    )
}

internal fun LangParser.parseModifiersAndAnnotations(): Set<String> {
    val modifiers = mutableSetOf<String>()
    while (true) {
        when {
            peek().isSymbol("@") -> skipAnnotation()
            peek().kind == TokenKind.IDENT &&
                peek().text in MODIFIER_WORDS &&
                peek().text != "vararg" &&
                modifierLookahead() -> {
                modifiers += advance().text
            }
            else -> return modifiers
        }
        skipNewlines()
    }
}

private fun LangParser.skipAnnotation() {
    advance()
    if (peek().kind == TokenKind.IDENT && peekAt(1).isSymbol(":")) {
        advance()
        advance()
    }
    expectIdentOrKeyword()
    while (peek().isSymbol(".")) {
        advance()
        expectIdentOrKeyword()
    }
    if (peek().isSymbol("(")) skipBalanced("(", ")")
    if (peek().isSymbol("[")) skipBalanced("[", "]")
}

private fun LangParser.skipBalanced(open: String, close: String) {
    var depth = 0
    while (true) {
        val token = advance()
        when {
            token.kind == TokenKind.EOF -> fail("unterminated '$open'")
            token.isSymbol(open) -> depth++
            token.isSymbol(close) -> {
                depth--
                if (depth == 0) return
            }
        }
    }
}

private fun LangParser.modifierLookahead(): Boolean {
    val next = peekAt(1)
    return next.kind == TokenKind.IDENT ||
        next.isKeyword("class") ||
        next.isKeyword("fun") ||
        next.isKeyword("val") ||
        next.isKeyword("var") ||
        next.isKeyword("object") ||
        next.isKeyword("interface") ||
        next.isSymbol("@") ||
        next.isSymbol("(")
}

internal fun LangParser.parseClassDecl(modifiers: Set<String>): ClassDecl {
    val span = peek().span
    val isInterface = peek().isKeyword("interface")
    advance()
    val name = expectIdent()
    val typeParams = if (peek().isSymbol("<")) parseTypeParams() else emptyList()
    skipNewlines()
    parseModifiersAndAnnotations()
    if (peek().isIdentText("constructor")) advance()
    var ctorParams: List<Param> = emptyList()
    if (peek().isSymbol("(")) ctorParams = parseCtorParams()
    val supertypes = parseSupertypes()
    skipNewlines()
    val kind = when {
        isInterface -> ClassKind.INTERFACE
        "data" in modifiers -> ClassKind.DATA
        "sealed" in modifiers -> ClassKind.SEALED
        "value" in modifiers -> ClassKind.VALUE
        "annotation" in modifiers -> ClassKind.ANNOTATION
        "enum" in modifiers -> ClassKind.ENUM
        else -> ClassKind.CLASS
    }
    var members: List<MemberDecl> = emptyList()
    var entries: List<EnumEntry> = emptyList()
    if (matchSymbol("{")) {
        if (kind == ClassKind.ENUM) entries = parseEnumEntries()
        members = parseMemberList()
        expectSymbol("}")
    }
    return ClassDecl(name, kind, typeParams, ctorParams, supertypes, members, entries, modifiers, span)
}

private fun LangParser.parseEnumEntries(): List<EnumEntry> {
    val entries = mutableListOf<EnumEntry>()
    while (true) {
        skipNewlines()
        if (peek().isSymbol("}") || peek().isSymbol(";")) break
        if (peek().kind != TokenKind.IDENT) break
        val name = advance().text
        var args: List<CallArg> = emptyList()
        if (peek().isSymbol("(")) {
            val call = parseCallArgs(NameExpr(name, peek().span), safe = false, trailingLambda = false) as CallExpr
            args = call.args
        }
        var members: List<MemberDecl> = emptyList()
        if (matchSymbol("{")) {
            members = parseMemberList()
            expectSymbol("}")
        }
        entries += EnumEntry(name, args, members)
        if (!matchSymbol(",")) break
    }
    matchSymbol(";")
    return entries
}

internal fun LangParser.parseObjectDecl(modifiers: Set<String>): ClassDecl {
    val span = advance().span
    val name = if (peek().kind == TokenKind.IDENT) advance().text else "Companion"
    val supertypes = parseSupertypes()
    skipNewlines()
    var members: List<MemberDecl> = emptyList()
    if (matchSymbol("{")) {
        members = parseMemberList()
        expectSymbol("}")
    }
    val kind = if ("companion" in modifiers) ClassKind.OBJECT else ClassKind.OBJECT
    return ClassDecl(name, kind, emptyList(), emptyList(), supertypes, members, emptyList(), modifiers, span)
}

internal fun LangParser.parseObjectExpr(): Expr {
    val span = advance().span
    val supertypes = parseSupertypes()
    skipNewlines()
    var members: List<MemberDecl> = emptyList()
    if (matchSymbol("{")) {
        members = parseMemberList()
        expectSymbol("}")
    }
    return ObjectExpr(supertypes, members, span)
}

private fun LangParser.parseSupertypes(): List<SuperType> {
    if (!matchSymbol(":")) return emptyList()
    skipNewlines()
    val supertypes = mutableListOf<SuperType>()
    while (true) {
        val type = parseType()
        var ctorArgs: List<CallArg>? = null
        var delegate: Expr? = null
        when {
            peek().isSymbol("(") -> {
                val call = parseCallArgs(
                    NameExpr(type.name, peek().span),
                    safe = false,
                    trailingLambda = false,
                ) as CallExpr
                ctorArgs = call.args
            }
            peek().isIdentText("by") -> {
                advance()
                delegate = parseExpression()
            }
        }
        supertypes += SuperType(type, ctorArgs, delegate)
        skipNewlines()
        if (!matchSymbol(",")) break
        skipNewlines()
    }
    return supertypes
}

internal fun LangParser.parseMemberList(): List<MemberDecl> {
    val members = mutableListOf<MemberDecl>()
    while (true) {
        skipNewlines()
        if (peek().isSymbol("}") || atEof()) return members
        members += parseMember()
    }
}

private fun LangParser.parseMember(): MemberDecl {
    val modifiers = parseModifiersAndAnnotations()
    return when {
        peek().isKeyword("class") || peek().isKeyword("interface") -> parseClassDecl(modifiers)
        peek().isKeyword("object") -> parseObjectDecl(modifiers)
        peek().isKeyword("fun") -> parseFunDecl(modifiers)
        peek().isKeyword("val") || peek().isKeyword("var") -> parsePropertyDecl(modifiers)
        peek().isIdentText("init") -> {
            val span = advance().span
            skipNewlines()
            InitBlock(parseBranchBody(), span)
        }
        peek().isIdentText("constructor") -> parseSecondaryCtor()
        peek().isKeyword("typealias") -> parseTypealias()
        else -> fail("expected member declaration")
    }
}

private fun LangParser.parseSecondaryCtor(): SecondaryCtor {
    val span = advance().span
    val params = parseParams()
    var delegation: List<CallArg> = emptyList()
    if (matchSymbol(":")) {
        skipNewlines()
        expectIdentOrKeyword()
        val call = parseCallArgs(NameExpr("this", span), safe = false, trailingLambda = false) as CallExpr
        delegation = call.args
    }
    skipNewlines()
    val body = if (peek().isSymbol("{")) parseBranchBody() else emptyList()
    return SecondaryCtor(params, delegation, body, span)
}

internal fun LangParser.parseFunDecl(modifiers: Set<String>): FunDecl {
    val span = advance().span
    val typeParams = if (peek().isSymbol("<")) parseTypeParams() else emptyList()
    skipNewlines()
    var receiver: TypeRef? = null
    var name: String
    if (peek().isSymbol("(")) {
        val type = parseType()
        if (!matchSymbol(".")) fail("expected '.' after receiver type")
        receiver = type
        name = expectIdentOrKeyword()
    } else {
        val first = expectIdentOrKeyword()
        if (peek().isSymbol(".") && peekAt(1).kind == TokenKind.IDENT) {
            advance()
            receiver = TypeRef(first)
            name = expectIdentOrKeyword()
        } else {
            name = first
        }
    }
    if (peek().isSymbol("<")) parseTypeParams()
    val params = parseParams()
    var returnType: TypeRef? = null
    if (matchSymbol(":")) returnType = parseType()
    skipWhereClause()
    skipNewlines()
    var body: List<Stmt>? = null
    var expressionBody: Expr? = null
    when {
        matchSymbol("=") -> {
            skipNewlines()
            expressionBody = parseExpression()
        }
        peek().isSymbol("{") -> {
            advance()
            body = parseBlockBody()
            expectSymbol("}")
        }
    }
    return FunDecl(name, typeParams, receiver, params, returnType, body, expressionBody, modifiers, span)
}

private fun LangParser.skipWhereClause() {
    if (!peek().isIdentText("where")) return
    while (!peek().isSymbol("{") && !peek().isSymbol("=") && peek().kind != TokenKind.NEWLINE && !atEof()) {
        advance()
    }
}

internal fun LangParser.parsePropertyDecl(modifiers: Set<String>): PropertyDecl {
    val span = peek().span
    val mutable = peek().isKeyword("var")
    advance()
    val typeParams = if (peek().isSymbol("<")) parseTypeParams() else emptyList()
    var receiver: TypeRef? = null
    var name: String
    val first = expectIdentOrKeyword()
    if (peek().isSymbol(".") && peekAt(1).kind == TokenKind.IDENT) {
        advance()
        receiver = TypeRef(first)
        name = expectIdentOrKeyword()
    } else {
        name = first
    }
    val type = if (matchSymbol(":")) parseType() else null
    var initializer: Expr? = null
    var delegate: Expr? = null
    when {
        matchSymbol("=") -> {
            skipNewlines()
            initializer = parseExpression()
        }
        peek().isIdentText("by") -> {
            advance()
            skipNewlines()
            delegate = parseExpression()
        }
    }
    val accessors = parseAccessors()
    val allModifiers = if (typeParams.isEmpty()) modifiers else modifiers + "generic"
    return PropertyDecl(
        name, mutable, type, receiver, initializer, delegate,
        accessors.getter, accessors.getterExpr, accessors.setter,
        accessors.setterParam, allModifiers, span,
    )
}

private class Accessors(
    val getter: List<Stmt>? = null,
    val getterExpr: Expr? = null,
    val setter: List<Stmt>? = null,
    val setterParam: String? = null,
)

private fun LangParser.parseAccessors(): Accessors {
    var getter: List<Stmt>? = null
    var getterExpr: Expr? = null
    var setter: List<Stmt>? = null
    var setterParam: String? = null
    while (true) {
        val saved = index
        skipNewlines()
        val isGet = peek().isIdentText("get")
        val isSet = peek().isIdentText("set")
        if (!isGet && !isSet) {
            index = saved
            break
        }
        advance()
        var param: String? = null
        if (matchSymbol("(")) {
            if (peek().kind == TokenKind.IDENT) param = advance().text
            if (matchSymbol(":")) parseType()
            expectSymbol(")")
        }
        if (matchSymbol(":")) parseType()
        skipNewlines()
        when {
            matchSymbol("=") -> {
                skipNewlines()
                if (isGet) getterExpr = parseExpression() else setter = listOf(ExprStmt(parseExpression(), peek().span))
            }
            peek().isSymbol("{") -> {
                advance()
                val body = parseBlockBody()
                expectSymbol("}")
                if (isGet) getter = body else setter = body
            }
            else -> fail("expected accessor body")
        }
        if (isSet) setterParam = param ?: "value"
    }
    return Accessors(getter, getterExpr, setter, setterParam)
}

internal fun LangParser.parseParams(): List<Param> {
    expectSymbol("(")
    skipNewlines()
    val params = mutableListOf<Param>()
    if (!peek().isSymbol(")")) {
        while (true) {
            params += parseParam()
            skipNewlines()
            if (!matchSymbol(",")) break
            skipNewlines()
            if (peek().isSymbol(")")) break
        }
    }
    skipNewlines()
    expectSymbol(")")
    return params
}

private fun LangParser.parseCtorParams(): List<Param> {
    expectSymbol("(")
    skipNewlines()
    val params = mutableListOf<Param>()
    if (!peek().isSymbol(")")) {
        while (true) {
            params += parseCtorParam()
            skipNewlines()
            if (!matchSymbol(",")) break
            skipNewlines()
            if (peek().isSymbol(")")) break
        }
    }
    skipNewlines()
    expectSymbol(")")
    return params
}

private fun LangParser.parseCtorParam(): Param {
    parseModifiersAndAnnotations()
    var isProperty = false
    var mutable = false
    when {
        peek().isKeyword("val") -> {
            advance()
            isProperty = true
        }
        peek().isKeyword("var") -> {
            advance()
            isProperty = true
            mutable = true
        }
    }
    val param = parseParam()
    return param.copy(isProperty = isProperty, mutableProperty = mutable)
}

private fun LangParser.parseParam(): Param {
    parseModifiersAndAnnotations()
    var isVararg = false
    if (peek().isIdentText("vararg")) {
        advance()
        isVararg = true
    }
    val token = peek()
    val name = expectIdent()
    val type = if (matchSymbol(":")) parseType() else null
    var default: Expr? = null
    if (matchSymbol("=")) {
        skipNewlines()
        default = parseExpression()
    }
    return Param(name, type, default, isVararg, span = token.span)
}

internal fun LangParser.parseTypeParams(): List<TypeParam> {
    expectSymbol("<")
    val params = mutableListOf<TypeParam>()
    while (true) {
        skipNewlines()
        var variance: String? = null
        if (peek().isIdentText("out") || peek().isIdentText("in")) variance = advance().text
        if (peek().isIdentText("reified")) advance()
        val name = expectIdent()
        val bound = if (matchSymbol(":")) parseType() else null
        params += TypeParam(name, bound, variance)
        skipNewlines()
        if (!matchSymbol(",")) break
    }
    expectSymbol(">")
    return params
}

internal fun LangParser.parseTypeArguments(): List<TypeRef> {
    expectSymbol("<")
    val args = mutableListOf<TypeRef>()
    while (true) {
        skipNewlines()
        if (matchSymbol("*")) {
            args += TypeRef("Any", nullable = true)
        } else {
            if (peek().isIdentText("out") || peek().isIdentText("in")) advance()
            args += parseType()
        }
        skipNewlines()
        if (!matchSymbol(",")) break
    }
    expectSymbol(">")
    return args
}

internal fun LangParser.parseType(): TypeRef {
    var type = parseTypeAtom()
    if (matchSymbol("?")) type = type.copy(nullable = true)
    return type
}

private fun LangParser.parseTypeAtom(): TypeRef {
    if (peek().isSymbol("(")) {
        advance()
        skipNewlines()
        if (peek().isSymbol(")")) {
            advance()
            return functionTypeRest(null, emptyList())
        }
        val first = parseType()
        if (matchSymbol(",")) {
            val params = mutableListOf(first)
            while (true) {
                skipNewlines()
                params += parseType()
                if (!matchSymbol(",")) break
            }
            skipNewlines()
            expectSymbol(")")
            return functionTypeRest(null, params)
        }
        skipNewlines()
        expectSymbol(")")
        return if (peek().isSymbol("->")) functionTypeRest(null, listOf(first)) else first
    }
    if (peek().isIdentText("suspend")) advance()
    val name = qualifiedTypeName()
    var args: List<TypeRef> = emptyList()
    if (peek().isSymbol("<")) args = parseTypeArguments()
    var type = TypeRef(name, args)
    if (matchSymbol("?")) type = type.copy(nullable = true)
    if (peek().isSymbol(".")) {
        val saved = index
        advance()
        if (peek().isSymbol("(")) {
            val fn = parseType()
            if (fn.isFunction) return fn.copy(receiver = type)
        }
        index = saved
    }
    return type
}

private fun LangParser.functionTypeRest(receiver: TypeRef?, params: List<TypeRef>): TypeRef {
    if (!matchSymbol("->")) fail("expected '->' in function type")
    val returnType = parseType()
    return TypeRef("Function", receiver = receiver, params = params, returnType = returnType)
}

private fun LangParser.qualifiedTypeName(): String {
    var name = expectIdentOrKeyword()
    while (peek().isSymbol(".") && peekAt(1).kind == TokenKind.IDENT) {
        advance()
        name = advance().text
    }
    return name
}

// -- statements ------------------------------------------------------------

internal fun LangParser.parseBlockBody(): List<Stmt> {
    val statements = mutableListOf<Stmt>()
    while (true) {
        skipNewlines()
        if (peek().isSymbol("}") || atEof()) return statements
        statements += parseStatement()
    }
}

internal fun LangParser.parseStatement(): Stmt {
    val modifiers = parseModifiersAndAnnotations()
    val token = peek()
    return when {
        token.isKeyword("val") || token.isKeyword("var") -> parseLocalDecl()
        token.isKeyword("fun") -> LocalFunStmt(parseFunDecl(modifiers), token.span)
        token.isKeyword("class") || token.isKeyword("interface") ->
            LocalClassStmt(parseClassDecl(modifiers), token.span)
        token.isKeyword("object") -> LocalClassStmt(parseObjectDecl(modifiers), token.span)
        token.isKeyword("for") -> parseFor(null)
        token.isKeyword("while") -> parseWhile(null)
        token.isKeyword("do") -> parseDoWhile(null)
        token.kind == TokenKind.IDENT && peekAt(1).isSymbol("@") -> parseLabeled()
        else -> parseExprOrAssign()
    }
}

private fun LangParser.parseLabeled(): Stmt {
    val label = advance().text
    advance()
    skipNewlines()
    return when {
        peek().isKeyword("for") -> parseFor(label)
        peek().isKeyword("while") -> parseWhile(label)
        peek().isKeyword("do") -> parseDoWhile(label)
        else -> parseExprOrAssign()
    }
}

private fun LangParser.parseLocalDecl(): Stmt {
    val span = peek().span
    val mutable = peek().isKeyword("var")
    advance()
    val names = mutableListOf<String>()
    if (matchSymbol("(")) {
        names += expectIdent()
        while (matchSymbol(",")) {
            skipNewlines()
            names += expectIdent()
        }
        expectSymbol(")")
    } else {
        names += expectIdent()
    }
    val type = if (matchSymbol(":")) parseType() else null
    var initializer: Expr? = null
    var delegate: Expr? = null
    when {
        matchSymbol("=") -> {
            skipNewlines()
            initializer = parseExpression()
        }
        peek().isIdentText("by") -> {
            advance()
            skipNewlines()
            delegate = parseExpression()
        }
    }
    return LocalDecl(names, mutable, type, initializer, delegate, span)
}

private fun LangParser.parseFor(label: String?): Stmt {
    val span = advance().span
    expectSymbol("(")
    skipNewlines()
    val names = mutableListOf<String>()
    if (matchSymbol("(")) {
        names += expectIdent()
        while (matchSymbol(",")) names += expectIdent()
        expectSymbol(")")
    } else {
        names += expectIdent()
    }
    if (matchSymbol(":")) parseType()
    if (!matchKeyword("in")) fail("expected 'in' in for loop")
    skipNewlines()
    val iterable = parseExpression()
    skipNewlines()
    expectSymbol(")")
    skipNewlines()
    return ForStmt(names, iterable, parseBranchBody(), label, span)
}

private fun LangParser.parseWhile(label: String?): Stmt {
    val span = advance().span
    expectSymbol("(")
    skipNewlines()
    val condition = parseExpression()
    skipNewlines()
    expectSymbol(")")
    skipNewlines()
    return WhileStmt(condition, parseBranchBody(), doWhile = false, label = label, span = span)
}

private fun LangParser.parseDoWhile(label: String?): Stmt {
    val span = advance().span
    skipNewlines()
    val body = parseBranchBody()
    skipNewlines()
    if (!matchKeyword("while")) fail("expected 'while' after do block")
    expectSymbol("(")
    skipNewlines()
    val condition = parseExpression()
    skipNewlines()
    expectSymbol(")")
    return WhileStmt(condition, body, doWhile = true, label = label, span = span)
}

private fun LangParser.parseExprOrAssign(): Stmt {
    val expr = parseExpression()
    val op = peek().text
    if (peek().kind == TokenKind.SYMBOL && op in ASSIGN_OPS) {
        advance()
        skipNewlines()
        return AssignStmt(expr, op, parseExpression(), expr.span)
    }
    return ExprStmt(expr, expr.span)
}

internal fun LangParser.parseLoopAsExpr(): Expr {
    val stmt = parseStatement()
    return LoopExpr(stmt, stmt.span)
}

public data class LoopExpr(public val stmt: Stmt, override val span: LangSpan) : Expr

private val ASSIGN_OPS: Set<String> = setOf("=", "+=", "-=", "*=", "/=", "%=")
