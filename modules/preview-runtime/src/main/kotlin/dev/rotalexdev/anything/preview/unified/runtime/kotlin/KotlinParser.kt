package dev.rotalexdev.anything.preview.unified.runtime.kotlin

/**
 * Lexer + recursive-descent parser for the broad Kotlin subset (5B).
 *
 * Corpus-guided scope: what real preview/component source contains —
 * declarations with annotations and modifiers, data/sealed/enum/object/
 * interface types, extension functions, default/named/vararg parameters,
 * destructuring, delegates, string templates, when/if/try as expressions,
 * loops with labels, safe calls, elvis, ranges with step/downTo/until,
 * infix calls, trailing lambdas, member/index chains across lines.
 * Type annotations are parsed and recorded as written (they feed the
 * API-surface model) but not type-checked: previews need values, and a
 * type error in source is the IDE/compiler's diagnostic, not the
 * preview's. Anything outside the subset is a [KParseException] with a
 * position, never a silent mis-parse.
 */

public data class KPos(public val line: Int, public val column: Int)

public sealed interface KExpr {
    public val pos: KPos
}

public data class KLit(public val value: KValue, override val pos: KPos) : KExpr
public data class KTemplate(public val parts: List<KTemplatePart>, override val pos: KPos) : KExpr
public sealed interface KTemplatePart {
    public data class Text(public val text: String) : KTemplatePart
    public data class Embedded(public val expr: KExpr) : KTemplatePart
}

public data class KName(public val name: String, override val pos: KPos) : KExpr
public data class KMember(
    public val receiver: KExpr,
    public val name: String,
    public val safe: Boolean,
    override val pos: KPos,
) : KExpr

public data class KIndex(
    public val receiver: KExpr,
    public val index: KExpr,
    val safe: Boolean,
    override val pos: KPos,
) : KExpr
public data class KArg(
    public val name: String?,
    public val expr: KExpr,
    public val spread: Boolean,
    public val pos: KPos,
)
public data class KCall(
    public val callee: KExpr,
    public val args: List<KArg>,
    public val trailingLambda: KLambdaExpr?,
    override val pos: KPos,
) : KExpr {
    public fun allArgs(): List<KArg> = if (trailingLambda == null) {
        args
    } else {
        args + KArg(null, trailingLambda, spread = false, trailingLambda.pos)
    }
}

public data class KLambdaExpr(
    public val params: List<String>,
    public val destructuredParams: List<List<String>>,
    public val implicitIt: Boolean,
    public val body: List<KStmt>,
    override val pos: KPos,
) : KExpr

public data class KBinary(
    public val op: String,
    public val left: KExpr,
    public val right: KExpr,
    override val pos: KPos,
) : KExpr

public data class KUnary(
    public val op: String,
    public val expr: KExpr,
    public val postfix: Boolean,
    override val pos: KPos,
) : KExpr

public data class KIf(
    public val condition: KExpr,
    public val thenBody: List<KStmt>,
    public val elseBody: List<KStmt>?,
    override val pos: KPos,
) : KExpr

public data class KWhenBranch(
    /** Null conditions = else branch. Each condition may be `is T` / `in x` / value. */
    public val conditions: List<KWhenCondition>?,
    public val body: List<KStmt>,
    public val pos: KPos,
)

public sealed interface KWhenCondition {
    public data class Value(public val expr: KExpr) : KWhenCondition
    public data class IsType(public val typeName: String, public val negated: Boolean) : KWhenCondition
    public data class InRange(public val expr: KExpr, public val negated: Boolean) : KWhenCondition
}

public data class KWhen(
    public val subject: KExpr?,
    /** `when (val x = …)` subject binding name, if any. */
    public val subjectName: String?,
    public val branches: List<KWhenBranch>,
    override val pos: KPos,
) : KExpr

public data class KCatch(
    public val name: String?,
    public val typeName: String?,
    public val body: List<KStmt>,
    public val pos: KPos,
)
public data class KTry(
    public val body: List<KStmt>,
    public val catches: List<KCatch>,
    public val finallyBody: List<KStmt>?,
    override val pos: KPos,
) : KExpr

public data class KThrow(public val expr: KExpr, override val pos: KPos) : KExpr

public sealed interface KStmt {
    public val pos: KPos
}

public data class KParam(
    public val name: String,
    public val typeName: String?,
    public val defaultValue: KExpr?,
    public val isVararg: Boolean = false,
    public val isProperty: Boolean = false,
    public val isMutableProperty: Boolean = false,
    public val annotations: List<KAnnotationUse> = emptyList(),
    public val pos: KPos = KPos(0, 0),
)

public data class KAnnotationUse(
    public val name: String,
    public val qualifiedName: String,
    public val args: List<KArg>,
    public val pos: KPos,
)

public data class KValDecl(
    public val name: String?,
    public val destructured: List<String>,
    public val mutable: Boolean,
    public val typeName: String?,
    public val initializer: KExpr?,
    public val delegate: KExpr?,
    public val getter: KExpr?,
    public val annotations: List<KAnnotationUse>,
    override val pos: KPos,
) : KStmt

public data class KAssign(
    public val target: KExpr,
    public val op: String,
    public val value: KExpr,
    override val pos: KPos,
) : KStmt

public data class KExprStmt(public val expr: KExpr, override val pos: KPos) : KStmt
public data class KReturn(public val expr: KExpr?, public val label: String?, override val pos: KPos) : KStmt
public data class KBreak(public val label: String?, override val pos: KPos) : KStmt
public data class KContinue(public val label: String?, override val pos: KPos) : KStmt

public data class KFor(
    public val variable: String?,
    public val destructured: List<String>,
    public val iterable: KExpr,
    public val body: List<KStmt>,
    public val label: String?,
    override val pos: KPos,
) : KStmt

public data class KWhile(
    public val condition: KExpr,
    public val body: List<KStmt>,
    public val doWhile: Boolean,
    public val label: String?,
    override val pos: KPos,
) : KStmt

public data class KFunDecl(
    public val name: String,
    public val receiverType: String?,
    public val params: List<KParam>,
    public val returnType: String?,
    public val body: List<KStmt>,
    public val expressionBody: KExpr?,
    public val annotations: List<KAnnotationUse>,
    public val modifiers: Set<String>,
    public val typeParameters: List<String>,
    override val pos: KPos,
) : KStmt {
    public fun hasAnnotation(name: String): Boolean = annotations.any { it.name == name }
}

public enum class KClassKind { Class, DataClass, Object, Enum, Interface, SealedClass, AnnotationClass, ValueClass }

public data class KEnumEntry(public val name: String, public val args: List<KArg>, public val pos: KPos)

public data class KClassDecl(
    public val name: String,
    public val kind: KClassKind,
    public val constructorParams: List<KParam>,
    public val supertypes: List<String>,
    public val members: List<KStmt>,
    public val enumEntries: List<KEnumEntry>,
    public val annotations: List<KAnnotationUse>,
    public val modifiers: Set<String>,
    override val pos: KPos,
) : KStmt

public data class KTypeAlias(public val name: String, public val aliasedType: String, override val pos: KPos) : KStmt

/** A parsed file: package, imports and top-level declarations/statements. */
public data class KProgram(
    public val packageName: String?,
    public val imports: List<String>,
    public val statements: List<KStmt>,
) {
    public val functions: List<KFunDecl> get() = statements.filterIsInstance<KFunDecl>()
    public val classes: List<KClassDecl> get() = statements.filterIsInstance<KClassDecl>()
}

// ---------------------------------------------------------------------------
// Lexer
// ---------------------------------------------------------------------------

internal enum class TokKind { Ident, Number, Str, CharLit, Symbol, Newline, Eof }

internal data class Tok(
    val kind: TokKind,
    val text: String,
    val pos: KPos,
    val templateParts: List<RawTemplatePart>? = null,
)

internal sealed interface RawTemplatePart {
    data class Text(val text: String) : RawTemplatePart
    data class ExprSource(val source: String, val pos: KPos) : RawTemplatePart
}

internal class KotlinLexer(private val source: String) {
    private var index = 0
    private var line = 1
    private var column = 1

    fun tokenize(): List<Tok> {
        val out = ArrayList<Tok>()
        while (index < source.length) {
            val c = source[index]
            when {
                c == '\n' -> {
                    out.add(Tok(TokKind.Newline, "\n", pos()))
                    advance()
                }
                c.isWhitespace() -> advance()
                c == '/' && peek(1) == '/' -> {
                    while (index < source.length && source[index] != '\n') advance()
                }
                c == '/' && peek(1) == '*' -> skipBlockComment()
                c == '"' -> out.add(lexString())
                c == '\'' -> out.add(lexChar())
                c == '`' -> out.add(lexBacktickIdent())
                c.isDigit() -> out.add(lexNumber())
                c.isLetter() || c == '_' -> out.add(lexIdent())
                else -> out.add(lexSymbol())
            }
        }
        out.add(Tok(TokKind.Eof, "", pos()))
        return out
    }

    private fun pos(): KPos = KPos(line, column)
    private fun peek(offset: Int): Char = source.getOrElse(index + offset) { ' ' }

    private fun advance(): Char {
        val c = source[index++]
        if (c == '\n') {
            line++
            column = 1
        } else {
            column++
        }
        return c
    }

    private fun skipBlockComment() {
        val start = pos()
        advance()
        advance()
        var depth = 1
        while (index < source.length && depth > 0) {
            when {
                source[index] == '/' && peek(1) == '*' -> {
                    depth++
                    advance()
                    advance()
                }
                source[index] == '*' && peek(1) == '/' -> {
                    depth--
                    advance()
                    advance()
                }
                else -> advance()
            }
        }
        if (depth > 0) throw KParseException("unterminated block comment", start.line, start.column)
    }

    private fun lexIdent(): Tok {
        val start = pos()
        val sb = StringBuilder()
        while (index < source.length && (source[index].isLetterOrDigit() || source[index] == '_')) {
            sb.append(advance())
        }
        return Tok(TokKind.Ident, sb.toString(), start)
    }

    private fun lexBacktickIdent(): Tok {
        val start = pos()
        advance()
        val sb = StringBuilder()
        while (index < source.length && source[index] != '`') sb.append(advance())
        if (index >= source.length) throw KParseException("unterminated backtick identifier", start.line, start.column)
        advance()
        return Tok(TokKind.Ident, sb.toString(), start)
    }

    private fun lexNumber(): Tok {
        val start = pos()
        val sb = StringBuilder()
        if (source[index] == '0' && (peek(1) == 'x' || peek(1) == 'X' || peek(1) == 'b' || peek(1) == 'B')) {
            sb.append(advance())
            sb.append(advance())
            while (index < source.length && (source[index].isLetterOrDigit() || source[index] == '_')) {
                sb.append(advance())
            }
            return Tok(TokKind.Number, sb.toString(), start)
        }
        while (index < source.length && (source[index].isDigit() || source[index] == '_')) sb.append(advance())
        // Fraction: '.' only when followed by a digit (so `1.dp` / `1..5` stay intact).
        if (index < source.length && source[index] == '.' && peek(1).isDigit()) {
            sb.append(advance())
            while (index < source.length && (source[index].isDigit() || source[index] == '_')) sb.append(advance())
        }
        if (index < source.length && (source[index] == 'e' || source[index] == 'E')) {
            val next = peek(1)
            if (next.isDigit() || next == '+' || next == '-') {
                sb.append(advance())
                if (source[index] == '+' || source[index] == '-') sb.append(advance())
                while (index < source.length && source[index].isDigit()) sb.append(advance())
            }
        }
        while (index < source.length && source[index] in "fFLlUu") sb.append(advance())
        return Tok(TokKind.Number, sb.toString(), start)
    }

    private fun lexChar(): Tok {
        val start = pos()
        advance()
        val sb = StringBuilder()
        while (index < source.length && source[index] != '\'') {
            if (source[index] == '\\') {
                sb.append(advance())
                if (index < source.length) sb.append(advance())
            } else {
                sb.append(advance())
            }
        }
        if (index >= source.length) throw KParseException("unterminated character literal", start.line, start.column)
        advance()
        return Tok(TokKind.CharLit, sb.toString(), start)
    }

    private fun lexString(): Tok {
        val start = pos()
        val raw = source.startsWith("\"\"\"", index)
        val parts = ArrayList<RawTemplatePart>()
        val text = StringBuilder()
        fun flushText() {
            if (text.isNotEmpty()) {
                parts.add(RawTemplatePart.Text(text.toString()))
                text.clear()
            }
        }
        if (raw) {
            advance()
            advance()
            advance()
            while (index < source.length && !source.startsWith("\"\"\"", index)) {
                if (source[index] == '$') {
                    if (!tryTemplate(parts, ::flushText)) text.append(advance())
                } else {
                    text.append(advance())
                }
            }
            if (index >= source.length) throw KParseException("unterminated raw string", start.line, start.column)
            advance()
            advance()
            advance()
        } else {
            advance()
            while (index < source.length && source[index] != '"') {
                when {
                    source[index] == '\n' ->
                        throw KParseException("unterminated string literal", start.line, start.column)
                    source[index] == '\\' -> {
                        advance()
                        if (index >= source.length) break
                        text.append(readEscape(start))
                    }
                    source[index] == '$' -> {
                        if (!tryTemplate(parts, ::flushText)) text.append(advance())
                    }
                    else -> text.append(advance())
                }
            }
            if (index >= source.length) throw KParseException("unterminated string literal", start.line, start.column)
            advance()
        }
        flushText()
        return Tok(TokKind.Str, "", start, parts)
    }

    /** At a '$': consumes `$name` / `${…}` into [parts]; false when it's a literal $. */
    private fun tryTemplate(parts: MutableList<RawTemplatePart>, flushText: () -> Unit): Boolean {
        val start = pos()
        val next = peek(1)
        if (next == '{') {
            flushText()
            advance()
            advance()
            val sb = StringBuilder()
            var depth = 1
            while (index < source.length && depth > 0) {
                val c = source[index]
                when {
                    c == '{' -> {
                        depth++
                        sb.append(advance())
                    }
                    c == '}' -> {
                        depth--
                        if (depth > 0) sb.append(advance()) else advance()
                    }
                    c == '"' -> {
                        // Copy nested string verbatim so braces inside don't count.
                        sb.append(advance())
                        while (index < source.length && source[index] != '"') {
                            if (source[index] == '\\') sb.append(advance())
                            if (index < source.length) sb.append(advance())
                        }
                        if (index < source.length) sb.append(advance())
                    }
                    else -> sb.append(advance())
                }
            }
            if (depth > 0) throw KParseException("unterminated string template", start.line, start.column)
            parts.add(RawTemplatePart.ExprSource(sb.toString(), start))
            return true
        }
        if (next.isLetter() || next == '_') {
            flushText()
            advance()
            val sb = StringBuilder()
            while (index < source.length && (source[index].isLetterOrDigit() || source[index] == '_')) {
                sb.append(advance())
            }
            parts.add(RawTemplatePart.ExprSource(sb.toString(), start))
            return true
        }
        return false
    }

    private fun readEscape(start: KPos): Char = when (val c = advance()) {
        'n' -> '\n'
        't' -> '\t'
        'r' -> '\r'
        'b' -> '\b'
        '\\' -> '\\'
        '"' -> '"'
        '\'' -> '\''
        '$' -> '$'
        'u' -> {
            var code = 0
            repeat(4) {
                if (index >= source.length) throw KParseException("bad unicode escape", start.line, start.column)
                val digit = advance().digitToIntOrNull(16)
                    ?: throw KParseException("bad unicode escape", start.line, start.column)
                code = code * 16 + digit
            }
            code.toChar()
        }
        else -> throw KParseException("unknown escape \\$c", start.line, start.column)
    }

    private fun lexSymbol(): Tok {
        val start = pos()
        val three = source.substring(index, minOf(index + 3, source.length))
        val two = source.substring(index, minOf(index + 2, source.length))
        val symbol = when {
            three == "..<" || three == "===" || three == "!==" -> three
            two in TWO_CHAR_SYMBOLS -> two
            else -> source[index].toString()
        }
        repeat(symbol.length) { advance() }
        return Tok(TokKind.Symbol, symbol, start)
    }

    private companion object {
        val TWO_CHAR_SYMBOLS = setOf(
            "?.", "::", "->", "==", "!=", "<=", ">=", "&&", "||", "++", "--",
            "+=", "-=", "*=", "/=", "%=", "..", "?:", "!!", "=>",
        )
    }
}

// ---------------------------------------------------------------------------
// Parser
// ---------------------------------------------------------------------------

public class KotlinParser(private val maxDepth: Int = 400) {
    private lateinit var tokens: List<Tok>
    private var index = 0
    private var depth = 0

    public fun parse(source: String): KProgram {
        tokens = KotlinLexer(source).tokenize()
        index = 0
        depth = 0
        var packageName: String? = null
        val imports = ArrayList<String>()
        skipSeparators()
        if (checkIdent("package")) {
            advance()
            packageName = parseQualifiedName()
            skipSeparators()
        }
        while (checkIdent("import")) {
            advance()
            var name = parseQualifiedName(allowStar = true)
            if (checkIdent("as")) {
                advance()
                name += " as " + expectIdent("import alias").text
            }
            imports.add(name)
            skipSeparators()
        }
        val statements = parseStatements(topLevel = true)
        return KProgram(packageName, imports, statements)
    }

    /** Parses a single expression (host snippets, template parts). */
    public fun parseExpressionOnly(source: String): KExpr {
        tokens = KotlinLexer(source).tokenize()
        index = 0
        depth = 0
        skipSeparators()
        val expr = parseExpression()
        skipSeparators()
        if (!atEof()) fail("unexpected trailing input '${current().text}'")
        return expr
    }

    // -- token helpers -------------------------------------------------------

    private fun current(): Tok = tokens[minOf(index, tokens.lastIndex)]
    private fun peekAt(offset: Int): Tok = tokens[minOf(index + offset, tokens.lastIndex)]
    private fun atEof(): Boolean = current().kind == TokKind.Eof
    private fun advance(): Tok = current().also { if (index < tokens.lastIndex) index++ }
    private fun checkIdent(text: String): Boolean = current().kind == TokKind.Ident && current().text == text

    private fun checkSymbol(text: String): Boolean = current().kind == TokKind.Symbol && current().text == text

    private fun matchIdent(text: String): Boolean = if (checkIdent(text)) {
        advance()
        true
    } else {
        false
    }
    private fun matchSymbol(text: String): Boolean = if (checkSymbol(text)) {
        advance()
        true
    } else {
        false
    }

    private fun expectSymbol(text: String): Tok {
        if (!checkSymbol(text)) fail("expected '$text', got '${current().text}'")
        return advance()
    }

    private fun expectIdent(what: String): Tok {
        if (current().kind != TokKind.Ident) fail("expected $what, got '${current().text}'")
        return advance()
    }

    private fun fail(message: String): Nothing {
        val pos = current().pos
        throw KParseException(message, pos.line, pos.column)
    }

    private fun skipNewlines() {
        while (current().kind == TokKind.Newline) advance()
    }

    private fun skipSeparators() {
        while (current().kind == TokKind.Newline || checkSymbol(";")) advance()
    }

    private fun <T> nested(block: () -> T): T {
        if (++depth > maxDepth) fail("nesting too deep (>$maxDepth)")
        try {
            return block()
        } finally {
            depth--
        }
    }

    private fun parseQualifiedName(allowStar: Boolean = false): String {
        val sb = StringBuilder(expectIdent("qualified name").text)
        while (checkSymbol(".")) {
            val next = peekAt(1)
            if (next.kind == TokKind.Ident) {
                advance()
                sb.append('.').append(advance().text)
            } else if (allowStar && next.kind == TokKind.Symbol && next.text == "*") {
                advance()
                advance()
                sb.append(".*")
                break
            } else {
                break
            }
        }
        return sb.toString()
    }

    // -- annotations & modifiers --------------------------------------------

    private fun parseAnnotations(): List<KAnnotationUse> {
        val out = ArrayList<KAnnotationUse>()
        while (checkSymbol("@")) {
            val at = advance()
            // Use-site target: @file:JvmName, @get:…, @param:…
            if (current().kind == TokKind.Ident && peekAt(1).text == ":") {
                advance()
                advance()
            }
            val qualified = parseQualifiedName()
            val args = if (checkSymbol("(")) parseArguments() else emptyList()
            out.add(KAnnotationUse(qualified.substringAfterLast('.'), qualified, args, at.pos))
            skipNewlines()
        }
        return out
    }

    private fun parseModifiers(): Set<String> {
        val out = LinkedHashSet<String>()
        while (current().kind == TokKind.Ident && current().text in MODIFIERS) {
            // Contextual modifiers (`value`, `data`, `sealed`, …) are also
            // ordinary identifiers: `value` alone is a variable reference,
            // not a value class. Only consume when a declaration follows.
            if (current().text in CONTEXTUAL_MODIFIERS) {
                var lookahead = index + 1
                while (lookahead < tokens.size && tokens[lookahead].kind == TokKind.Newline) {
                    lookahead++
                }
                val next = tokens.getOrNull(lookahead)?.text
                if (next !in DECLARATION_STARTERS && next !in MODIFIERS) break
            }
            out.add(advance().text)
        }
        return out
    }

    // -- statements ----------------------------------------------------------

    private fun parseStatements(topLevel: Boolean = false): List<KStmt> {
        val out = ArrayList<KStmt>()
        skipSeparators()
        while (!atEof() && !checkSymbol("}")) {
            out.add(parseStatement())
            skipSeparators()
        }
        if (!topLevel) expectSymbol("}")
        return out
    }

    private fun parseBlock(): List<KStmt> {
        expectSymbol("{")
        return nested { parseStatements() }
    }

    /** A block `{ … }` or a single statement/expression body. */
    private fun parseBody(): List<KStmt> {
        skipNewlines()
        return if (checkSymbol("{")) parseBlock() else listOf(parseStatement())
    }

    private fun parseStatement(): KStmt {
        val annotations = parseAnnotations()
        val modifiers = parseModifiers()
        val pos = current().pos
        // Label: name@
        var label: String? = null
        if (current().kind == TokKind.Ident &&
            peekAt(1).text == "@" &&
            current().text !in STATEMENT_KEYWORDS
        ) {
            label = advance().text
            advance()
            skipNewlines()
        }
        return when {
            checkIdent("fun") -> parseFunDecl(annotations, modifiers)
            checkIdent("class") ||
                checkIdent("interface") ||
                checkIdent("object") ||
                "data" in modifiers ||
                "sealed" in modifiers ||
                "enum" in modifiers ||
                "value" in modifiers ||
                "annotation" in modifiers ->
                parseClassDecl(annotations, modifiers)
            checkIdent("val") || checkIdent("var") -> parseValDecl(annotations)
            checkIdent("typealias") -> {
                advance()
                val name = expectIdent("typealias name").text
                skipTypeParameters()
                expectSymbol("=")
                KTypeAlias(name, parseType(), pos)
            }
            checkIdent("return") -> {
                advance()
                val returnLabel = if (matchSymbol("@")) expectIdent("return label").text else null
                val expr = if (current().kind == TokKind.Newline ||
                    checkSymbol(";") ||
                    checkSymbol("}") ||
                    atEof()
                ) {
                    null
                } else {
                    parseExpression()
                }
                KReturn(expr, returnLabel, pos)
            }
            checkIdent("break") -> {
                advance()
                KBreak(if (matchSymbol("@")) expectIdent("break label").text else null, pos)
            }
            checkIdent("continue") -> {
                advance()
                KContinue(if (matchSymbol("@")) expectIdent("continue label").text else null, pos)
            }
            checkIdent("for") -> parseFor(label)
            checkIdent("while") -> parseWhile(label, doWhile = false)
            checkIdent("do") -> parseWhile(label, doWhile = true)
            checkIdent("init") -> {
                advance()
                // init block: statements run at construction; modelled as a
                // synthetic function the evaluator invokes for instances.
                KFunDecl(
                    name = "<init>", receiverType = null, params = emptyList(),
                    returnType = null, body = parseBody(), expressionBody = null,
                    annotations = annotations, modifiers = modifiers,
                    typeParameters = emptyList(), pos = pos,
                )
            }
            checkIdent("constructor") -> parseSecondaryConstructor(annotations, modifiers)
            else -> {
                val expr = parseExpression()
                if (current().kind == TokKind.Symbol && current().text in ASSIGN_OPS) {
                    val op = advance().text
                    skipNewlines()
                    KAssign(expr, op, parseExpression(), pos)
                } else {
                    KExprStmt(expr, pos)
                }
            }
        }
    }

    private fun parseSecondaryConstructor(annotations: List<KAnnotationUse>, modifiers: Set<String>): KStmt {
        val pos = current().pos
        advance() // constructor
        val params = parseParameters()
        if (matchSymbol(":")) {
            // Delegation call `this(…)` / `super(…)`: parsed, arguments kept
            // as a leading expression statement the evaluator ignores.
            skipNewlines()
            if (current().kind == TokKind.Ident) advance()
            if (checkSymbol("(")) parseArguments()
        }
        skipNewlines()
        val body = if (checkSymbol("{")) parseBlock() else emptyList()
        return KFunDecl(
            name = "<constructor>", receiverType = null, params = params,
            returnType = null, body = body, expressionBody = null,
            annotations = annotations, modifiers = modifiers,
            typeParameters = emptyList(), pos = pos,
        )
    }

    private fun parseValDecl(annotations: List<KAnnotationUse>): KStmt {
        val pos = current().pos
        val mutable = advance().text == "var"
        skipTypeParameters()
        var name: String? = null
        var destructured: List<String> = emptyList()
        if (matchSymbol("(")) {
            val names = ArrayList<String>()
            while (!checkSymbol(")")) {
                skipNewlines()
                names.add(expectIdent("destructured name").text)
                if (matchSymbol(":")) parseType()
                skipNewlines()
                if (!matchSymbol(",")) break
            }
            expectSymbol(")")
            destructured = names
        } else {
            // Extension property `val String.x get() = …`: receiver skipped,
            // name kept (host bindings win for known extensions).
            val first = expectIdent("property name").text
            name = if (matchSymbol(".")) expectIdent("property name").text else first
        }
        var typeName: String? = null
        if (matchSymbol(":")) typeName = parseType()
        var initializer: KExpr? = null
        var delegate: KExpr? = null
        var getter: KExpr? = null
        skipNewlines()
        when {
            checkIdent("by") -> {
                advance()
                skipNewlines()
                delegate = parseExpression()
            }
            matchSymbol("=") -> {
                skipNewlines()
                initializer = parseExpression()
            }
        }
        // Custom getter/setter on following lines.
        val saved = index
        skipSeparators()
        if (checkIdent("get")) {
            advance()
            if (checkSymbol("(")) {
                advance()
                expectSymbol(")")
            }
            skipNewlines()
            getter = when {
                matchSymbol("=") -> {
                    skipNewlines()
                    parseExpression()
                }
                checkSymbol("{") -> null // block getter: body parsed below as lambda-ish
                else -> null
            }
            if (getter == null && checkSymbol("{")) {
                val body = parseBlock()
                getter = KLambdaExpr(emptyList(), emptyList(), false, body, pos)
            }
            // Optional setter after getter.
            val saved2 = index
            skipSeparators()
            if (checkIdent("set")) {
                advance()
                if (checkSymbol("(")) {
                    var depthParen = 0
                    do {
                        val t = advance()
                        if (t.text == "(") depthParen++
                        if (t.text == ")") depthParen--
                    } while (depthParen > 0 && !atEof())
                }
                skipNewlines()
                if (matchSymbol("=")) {
                    skipNewlines()
                    parseExpression()
                } else if (checkSymbol("{")) {
                    parseBlock()
                }
            } else {
                index = saved2
            }
        } else {
            index = saved
        }
        return KValDecl(name, destructured, mutable, typeName, initializer, delegate, getter, annotations, pos)
    }

    private fun parseFor(label: String?): KStmt {
        val pos = current().pos
        advance() // for
        skipNewlines()
        expectSymbol("(")
        skipNewlines()
        var variable: String? = null
        var destructured: List<String> = emptyList()
        if (matchSymbol("(")) {
            val names = ArrayList<String>()
            while (!checkSymbol(")")) {
                skipNewlines()
                names.add(expectIdent("for variable").text)
                if (matchSymbol(":")) parseType()
                skipNewlines()
                if (!matchSymbol(",")) break
            }
            expectSymbol(")")
            destructured = names
        } else {
            variable = expectIdent("for variable").text
            if (matchSymbol(":")) parseType()
        }
        skipNewlines()
        if (!matchIdent("in")) fail("expected 'in' in for loop")
        skipNewlines()
        val iterable = parseExpression()
        skipNewlines()
        expectSymbol(")")
        val body = parseBody()
        return KFor(variable, destructured, iterable, body, label, pos)
    }

    private fun parseWhile(label: String?, doWhile: Boolean): KStmt {
        val pos = current().pos
        if (doWhile) {
            advance() // do
            val body = parseBody()
            skipSeparators()
            if (!matchIdent("while")) fail("expected 'while' after do block")
            skipNewlines()
            expectSymbol("(")
            skipNewlines()
            val condition = parseExpression()
            skipNewlines()
            expectSymbol(")")
            return KWhile(condition, body, doWhile = true, label, pos)
        }
        advance() // while
        skipNewlines()
        expectSymbol("(")
        skipNewlines()
        val condition = parseExpression()
        skipNewlines()
        expectSymbol(")")
        return KWhile(condition, parseBody(), doWhile = false, label, pos)
    }

    private fun skipTypeParameters(): List<String> {
        if (!checkSymbol("<")) return emptyList()
        // Only a type-parameter list when followed by ident then , > or :.
        val names = ArrayList<String>()
        var depthAngle = 0
        var cursor = index
        var plausible = true
        while (cursor < tokens.size) {
            val t = tokens[cursor]
            when {
                t.text == "<" -> depthAngle++
                t.text == ">" -> {
                    depthAngle--
                    if (depthAngle == 0) {
                        cursor++
                        break
                    }
                }
                t.kind == TokKind.Newline || t.text == "{" || t.text == "(" -> {
                    plausible = false
                    break
                }
                depthAngle == 1 &&
                    t.kind == TokKind.Ident &&
                    t.text !in TYPE_PARAM_KEYWORDS -> names.add(t.text)
            }
            cursor++
        }
        if (!plausible || depthAngle != 0) return emptyList()
        index = cursor
        return names
    }

    private fun parseParameters(allowProperties: Boolean = false): List<KParam> {
        expectSymbol("(")
        val params = ArrayList<KParam>()
        skipNewlines()
        while (!checkSymbol(")")) {
            val annotations = parseAnnotations()
            val modifiers = parseModifiers()
            skipNewlines()
            var isProperty = false
            var isMutable = false
            if (allowProperties && (checkIdent("val") || checkIdent("var"))) {
                isMutable = advance().text == "var"
                isProperty = true
            }
            val isVararg = "vararg" in modifiers || matchIdent("vararg")
            val paramPos = current().pos
            val name = expectIdent("parameter name").text
            var typeName: String? = null
            if (matchSymbol(":")) typeName = parseType()
            var defaultValue: KExpr? = null
            skipNewlines()
            if (matchSymbol("=")) {
                skipNewlines()
                defaultValue = parseExpression()
            }
            params.add(
                KParam(name, typeName, defaultValue, isVararg, isProperty, isMutable, annotations, paramPos),
            )
            skipNewlines()
            if (!matchSymbol(",")) break
            skipNewlines()
        }
        skipNewlines()
        expectSymbol(")")
        return params
    }

    private fun parseFunDecl(annotations: List<KAnnotationUse>, modifiers: Set<String>): KStmt {
        val pos = current().pos
        advance() // fun
        val typeParameters = skipTypeParameters()
        skipNewlines()
        // Name, possibly extension `Receiver.name` or generic receiver.
        var receiverType: String? = null
        var name: String
        if (checkSymbol("(")) {
            // Function-type receiver: `fun (Int) -> Unit.invoke()` — rare; skip type.
            receiverType = parseType()
            expectSymbol(".")
            name = expectIdent("function name").text
        } else {
            val first = expectIdent("function name").text
            if (checkSymbol("<")) {
                // Generic receiver `fun List<T>.foo()`: consume type args.
                val typeArgs = skipTypeParameters()
                if (matchSymbol(".")) {
                    receiverType = first + if (typeArgs.isEmpty()) "" else "<${typeArgs.joinToString(",")}>"
                    name = expectIdent("function name").text
                } else {
                    name = first
                }
            } else if (matchSymbol(".")) {
                receiverType = first
                name = expectIdent("function name").text
            } else {
                name = first
            }
        }
        skipNewlines()
        val params = if (checkSymbol("(")) parseParameters() else emptyList()
        var returnType: String? = null
        skipNewlines()
        if (matchSymbol(":")) returnType = parseType()
        // where clause
        val saved = index
        skipNewlines()
        if (checkIdent("where")) {
            while (!checkSymbol("{") && !checkSymbol("=") && current().kind != TokKind.Newline && !atEof()) {
                advance()
            }
        } else {
            index = saved
        }
        skipNewlines()
        var body: List<KStmt> = emptyList()
        var expressionBody: KExpr? = null
        when {
            matchSymbol("=") -> {
                skipNewlines()
                expressionBody = parseExpression()
            }
            checkSymbol("{") -> body = parseBlock()
            else -> Unit // abstract/interface declaration
        }
        return KFunDecl(
            name, receiverType, params, returnType, body, expressionBody,
            annotations, modifiers, typeParameters, pos,
        )
    }

    private fun parseClassDecl(annotations: List<KAnnotationUse>, modifiers: Set<String>): KStmt {
        val pos = current().pos
        var kind = when {
            "data" in modifiers -> KClassKind.DataClass
            "sealed" in modifiers -> KClassKind.SealedClass
            "enum" in modifiers -> KClassKind.Enum
            "value" in modifiers -> KClassKind.ValueClass
            "annotation" in modifiers -> KClassKind.AnnotationClass
            else -> KClassKind.Class
        }
        when {
            checkIdent("interface") -> {
                advance()
                if (kind == KClassKind.Class) kind = KClassKind.Interface
            }
            checkIdent("object") -> {
                advance()
                kind = KClassKind.Object
            }
            checkIdent("class") -> advance()
            else -> Unit
        }
        skipNewlines()
        val name = if (current().kind == TokKind.Ident) advance().text else "<anonymous>"
        skipTypeParameters()
        skipNewlines()
        var constructorParams: List<KParam> = emptyList()
        if (checkIdent("constructor")) advance()
        if (checkSymbol("(")) constructorParams = parseParameters(allowProperties = true)
        val supertypes = ArrayList<String>()
        skipNewlines()
        if (matchSymbol(":")) {
            while (true) {
                skipNewlines()
                parseAnnotations()
                supertypes.add(parseType())
                skipNewlines()
                if (checkSymbol("(")) parseArguments() // supertype constructor call
                skipNewlines()
                if (checkIdent("by")) {
                    advance()
                    skipNewlines()
                    parseExpression()
                }
                skipNewlines()
                if (!matchSymbol(",")) break
            }
        }
        skipNewlines()
        val members = ArrayList<KStmt>()
        val enumEntries = ArrayList<KEnumEntry>()
        if (checkSymbol("{")) {
            advance()
            skipSeparators()
            if (kind == KClassKind.Enum) {
                // Entries until ';' or a declaration keyword.
                while (!atEof() && !checkSymbol("}") && !checkSymbol(";")) {
                    val entryAnnotations = parseAnnotations()
                    if (current().kind != TokKind.Ident) break
                    val entryPos = current().pos
                    val entryName = advance().text
                    val args = if (checkSymbol("(")) parseArguments() else emptyList()
                    if (checkSymbol("{")) parseBlock() // entry body: not modelled
                    enumEntries.add(KEnumEntry(entryName, args, entryPos))
                    skipNewlines()
                    if (!matchSymbol(",")) break
                    skipSeparators()
                }
                if (matchSymbol(";")) skipSeparators()
            }
            while (!atEof() && !checkSymbol("}")) {
                members.add(parseStatement())
                skipSeparators()
            }
            expectSymbol("}")
        }
        return KClassDecl(name, kind, constructorParams, supertypes, members, enumEntries, annotations, modifiers, pos)
    }

    /** Parses a written type and returns it as written (for the surface model). */
    private fun parseType(): String {
        skipNewlines()
        val sb = StringBuilder()
        // Annotations on type, suspend, etc.
        while (checkSymbol("@")) {
            parseAnnotations()
            skipNewlines()
        }
        if (matchIdent("suspend")) sb.append("suspend ")
        if (matchSymbol("(")) {
            sb.append('(')
            var first = true
            while (!checkSymbol(")")) {
                if (!first) sb.append(", ")
                first = false
                skipNewlines()
                // Named function-type parameter `name: Type`.
                if (current().kind == TokKind.Ident && peekAt(1).text == ":") {
                    sb.append(advance().text).append(": ")
                    advance()
                }
                sb.append(parseType())
                skipNewlines()
                if (!matchSymbol(",")) break
            }
            expectSymbol(")")
            sb.append(')')
        } else {
            sb.append(parseQualifiedName())
            if (checkSymbol("<")) {
                advance()
                sb.append('<')
                var first = true
                while (!checkSymbol(">")) {
                    if (!first) sb.append(", ")
                    first = false
                    skipNewlines()
                    if (matchSymbol("*")) {
                        sb.append('*')
                    } else {
                        // Variance projection.
                        if (checkIdent("in") || checkIdent("out")) sb.append(advance().text).append(' ')
                        sb.append(parseType())
                    }
                    skipNewlines()
                    if (!matchSymbol(",")) break
                }
                expectSymbol(">")
                sb.append('>')
            }
        }
        // Function type tail / nullable.
        while (true) {
            skipNewlines()
            when {
                checkSymbol("->") &&
                    (
                        sb.startsWith("(") ||
                            sb.contains(".(") ||
                            sb.startsWith("suspend")
                        ) -> {
                    // Function-type tail only after a parenthesised
                    // parameter list; a bare `is String ->` arrow belongs
                    // to the when branch, not the type.
                    advance()
                    sb.append(" -> ").append(parseType())
                }
                checkSymbol("?") -> {
                    advance()
                    sb.append('?')
                }
                checkSymbol(".") && peekAt(1).kind == TokKind.Ident -> {
                    // Nested type `Outer.Inner` after generics.
                    advance()
                    sb.append('.').append(advance().text)
                }
                else -> return sb.toString()
            }
        }
    }

    // -- expressions ---------------------------------------------------------

    public fun parseExpression(): KExpr = nested { parseElvis() }

    private fun parseElvis(): KExpr {
        var left = parseOr()
        while (true) {
            val saved = index
            skipNewlines()
            if (checkSymbol("?:")) {
                val pos = advance().pos
                skipNewlines()
                left = KBinary("?:", left, parseOr(), pos)
            } else {
                index = saved
                return left
            }
        }
    }

    private fun parseBinaryLevel(next: () -> KExpr, ops: Set<String>): KExpr {
        var left = next()
        while (true) {
            val saved = index
            // Operator may start the next line (Kotlin style chains).
            var skippedNewline = false
            while (current().kind == TokKind.Newline) {
                advance()
                skippedNewline = true
            }
            val op = when {
                current().kind == TokKind.Symbol && current().text in ops -> current().text
                current().kind == TokKind.Ident && current().text in ops -> current().text
                else -> null
            }
            if (op == null) {
                index = saved
                return left
            }
            // A leading '-'/'!' after a newline starts a new statement in
            // ambiguous cases; additive ops are only taken across lines
            // when they cannot start a statement.
            if (skippedNewline && (op == "-" || op == "!")) {
                index = saved
                return left
            }
            val pos = advance().pos
            skipNewlines()
            left = KBinary(op, left, next(), pos)
        }
    }

    private fun parseOr(): KExpr = parseBinaryLevel(::parseAnd, setOf("||"))
    private fun parseAnd(): KExpr = parseBinaryLevel(::parseEquality, setOf("&&"))
    private fun parseEquality(): KExpr = parseBinaryLevel(::parseComparison, setOf("==", "!=", "===", "!=="))

    private fun parseComparison(): KExpr {
        var left = parseRange()
        while (true) {
            val saved = index
            var skippedNewline = false
            while (current().kind == TokKind.Newline) {
                advance()
                skippedNewline = true
            }
            val pos = current().pos
            when {
                checkSymbol("<") || checkSymbol(">") || checkSymbol("<=") || checkSymbol(">=") -> {
                    val op = advance().text
                    skipNewlines()
                    left = KBinary(op, left, parseRange(), pos)
                }
                !skippedNewline && (checkIdent("is") || checkIdent("in")) -> {
                    val op = advance().text
                    skipNewlines()
                    val right = if (op == "is") {
                        KLit(KValue.KStr(parseType()), pos)
                    } else {
                        parseRange()
                    }
                    left = KBinary(op, left, right, pos)
                }
                !skippedNewline && checkSymbol("!") && (peekAt(1).text == "is" || peekAt(1).text == "in") -> {
                    advance()
                    val op = "!" + advance().text
                    skipNewlines()
                    val right = if (op == "!is") KLit(KValue.KStr(parseType()), pos) else parseRange()
                    left = KBinary(op, left, right, pos)
                }
                else -> {
                    index = saved
                    return left
                }
            }
        }
    }

    private fun parseRange(): KExpr {
        var left = parseAdditive()
        while (true) {
            val saved = index
            var skippedNewline = false
            while (current().kind == TokKind.Newline) {
                advance()
                skippedNewline = true
            }
            val pos = current().pos
            when {
                checkSymbol("..") || checkSymbol("..<") -> {
                    val op = advance().text
                    skipNewlines()
                    left = KBinary(op, left, parseAdditive(), pos)
                }
                !skippedNewline && current().kind == TokKind.Ident && current().text in INFIX_OPS -> {
                    val op = advance().text
                    skipNewlines()
                    left = KBinary("infix:$op", left, parseAdditive(), pos)
                }
                else -> {
                    index = saved
                    return left
                }
            }
        }
    }

    private fun parseAdditive(): KExpr = parseBinaryLevel(::parseMultiplicative, setOf("+", "-"))
    private fun parseMultiplicative(): KExpr = parseBinaryLevel(::parseUnary, setOf("*", "/", "%"))

    private fun parseUnary(): KExpr {
        val pos = current().pos
        return when {
            checkSymbol("-") || checkSymbol("+") || checkSymbol("!") -> {
                val op = advance().text
                KUnary(op, parseUnary(), postfix = false, pos)
            }
            checkSymbol("++") || checkSymbol("--") -> {
                val op = advance().text
                KUnary(op, parseUnary(), postfix = false, pos)
            }
            else -> parsePostfix()
        }
    }

    private fun parsePostfix(): KExpr {
        var expr = parsePrimary()
        while (true) {
            val saved = index
            // Member chains may continue on the next line with a leading dot.
            var skippedNewline = false
            while (current().kind == TokKind.Newline) {
                advance()
                skippedNewline = true
            }
            val pos = current().pos
            when {
                checkSymbol(".") || checkSymbol("?.") -> {
                    val safe = advance().text == "?."
                    skipNewlines()
                    if (checkSymbol("<")) skipTypeParameters()
                    val name = expectIdent("member name").text
                    expr = KMember(expr, name, safe, pos)
                }
                checkSymbol("::") -> {
                    advance()
                    val name = if (current().kind == TokKind.Ident) advance().text else "class"
                    expr = KMember(expr, "::$name", safe = false, pos)
                }
                checkSymbol("[") && !skippedNewline -> {
                    advance()
                    skipNewlines()
                    val indexExpr = parseExpression()
                    // Multi-index a[i, j] folds to a[i][j] approximation via pair.
                    var combined = indexExpr
                    while (matchSymbol(",")) {
                        skipNewlines()
                        combined = KCall(
                            KName("Pair", pos),
                            listOf(
                                KArg(null, combined, false, pos),
                                KArg(null, parseExpression(), false, pos),
                            ),
                            null,
                            pos,
                        )
                    }
                    skipNewlines()
                    expectSymbol("]")
                    expr = KIndex(expr, combined, safe = false, pos)
                }
                checkSymbol("(") && !skippedNewline -> {
                    val args = parseArguments()
                    val trailing = if (checkSymbol("{")) parseLambda() else null
                    expr = KCall(expr, args, trailing, pos)
                }
                checkSymbol("{") && !skippedNewline -> {
                    // Trailing lambda without parentheses: `Column { … }`.
                    expr = KCall(expr, emptyList(), parseLambda(), pos)
                }
                checkSymbol("!!") -> {
                    advance()
                    expr = KUnary("!!", expr, postfix = true, pos)
                }
                (checkSymbol("++") || checkSymbol("--")) && !skippedNewline -> {
                    val op = advance().text
                    expr = KUnary(op, expr, postfix = true, pos)
                }
                !skippedNewline && checkIdent("as") -> {
                    advance()
                    if (matchSymbol("?")) {
                        expr = KBinary("as?", expr, KLit(KValue.KStr(parseType()), pos), pos)
                    } else {
                        expr = KBinary("as", expr, KLit(KValue.KStr(parseType()), pos), pos)
                    }
                }
                else -> {
                    index = saved
                    return expr
                }
            }
        }
    }

    private fun parseArguments(): List<KArg> {
        expectSymbol("(")
        val args = ArrayList<KArg>()
        skipNewlines()
        while (!checkSymbol(")")) {
            val pos = current().pos
            val spread = matchSymbol("*")
            var name: String? = null
            if (current().kind == TokKind.Ident && peekAt(1).text == "=") {
                name = advance().text
                advance()
            }
            skipNewlines()
            args.add(KArg(name, parseExpression(), spread, pos))
            skipNewlines()
            if (!matchSymbol(",")) break
            skipNewlines()
        }
        skipNewlines()
        expectSymbol(")")
        return args
    }

    private fun parseLambda(): KLambdaExpr {
        val pos = current().pos
        expectSymbol("{")
        // Look ahead for `params ->` at this brace level.
        var params: List<String> = emptyList()
        var destructured: List<List<String>> = emptyList()
        var implicitIt = true
        val saved = index
        val scanned = scanLambdaParams()
        if (scanned != null) {
            params = scanned.first
            destructured = scanned.second
            implicitIt = false
        } else {
            index = saved
        }
        val body = nested { parseStatements() }
        return KLambdaExpr(params, destructured, implicitIt, body, pos)
    }

    /** If tokens ahead form `a, (b, c): Type ->`, consumes them and returns names. */
    private fun scanLambdaParams(): Pair<List<String>, List<List<String>>>? {
        var cursor = index
        fun tokAt(offset: Int): Tok = tokens[minOf(cursor + offset, tokens.lastIndex)]
        // Find '->' before any statement-ish token at depth 0.
        var depthParen = 0
        var arrowAt = -1
        var scan = cursor
        while (scan < tokens.size) {
            val t = tokens[scan]
            when {
                t.text == "(" -> depthParen++
                t.text == ")" -> depthParen--
                t.text == "->" && depthParen == 0 -> {
                    arrowAt = scan
                    break
                }
                t.text == "{" || t.text == "}" || (t.kind == TokKind.Newline && depthParen == 0) -> break
                t.kind == TokKind.Eof -> break
            }
            scan++
        }
        if (arrowAt < 0) return null
        // Validate the parameter list shape between here and the arrow.
        val params = ArrayList<String>()
        val destructured = ArrayList<List<String>>()
        var i = cursor
        var expectParam = true
        while (i < arrowAt) {
            val t = tokens[i]
            when {
                t.kind == TokKind.Newline || t.text == "," -> {
                    if (t.text == ",") expectParam = true
                    i++
                }
                t.text == "(" && expectParam -> {
                    val names = ArrayList<String>()
                    i++
                    while (i < arrowAt && tokens[i].text != ")") {
                        if (tokens[i].kind == TokKind.Ident) names.add(tokens[i].text)
                        i++
                    }
                    if (i >= arrowAt) return null
                    i++ // ')'
                    params.add(names.joinToString(","))
                    destructured.add(names)
                    expectParam = false
                }
                t.kind == TokKind.Ident && expectParam -> {
                    params.add(t.text)
                    destructured.add(emptyList())
                    i++
                    // Optional `: Type`
                    if (i < arrowAt && tokens[i].text == ":") {
                        i++
                        var angle = 0
                        while (i < arrowAt) {
                            val tt = tokens[i]
                            if (tt.text == "<") angle++
                            if (tt.text == ">") angle--
                            if (angle == 0 && (tt.text == ",")) break
                            i++
                        }
                    }
                    expectParam = false
                }
                else -> return null
            }
        }
        if (params.isEmpty()) return null
        index = arrowAt + 1
        return params to destructured
    }

    private fun parsePrimary(): KExpr {
        val tok = current()
        val pos = tok.pos
        return when {
            tok.kind == TokKind.Number -> {
                advance()
                KLit(parseNumber(tok.text, pos), pos)
            }
            tok.kind == TokKind.CharLit -> {
                advance()
                KLit(KValue.KChar(decodeChar(tok.text, pos)), pos)
            }
            tok.kind == TokKind.Str -> {
                advance()
                val parts = (tok.templateParts ?: emptyList()).map { part ->
                    when (part) {
                        is RawTemplatePart.Text -> KTemplatePart.Text(part.text)
                        is RawTemplatePart.ExprSource -> KTemplatePart.Embedded(
                            KotlinParser(maxDepth).parseExpressionOnly(part.source),
                        )
                    }
                }
                if (parts.size == 1 && parts.single() is KTemplatePart.Text) {
                    KLit(KValue.KStr((parts.single() as KTemplatePart.Text).text), pos)
                } else if (parts.isEmpty()) {
                    KLit(KValue.KStr(""), pos)
                } else {
                    KTemplate(parts, pos)
                }
            }
            checkSymbol("(") -> {
                advance()
                skipNewlines()
                val expr = parseExpression()
                skipNewlines()
                expectSymbol(")")
                expr
            }
            checkSymbol("{") -> parseLambda()
            checkSymbol("[") -> {
                // Lenient list literal (annotation args use it in real Kotlin).
                advance()
                val elements = ArrayList<KArg>()
                skipNewlines()
                while (!checkSymbol("]")) {
                    elements.add(KArg(null, parseExpression(), false, current().pos))
                    skipNewlines()
                    if (!matchSymbol(",")) break
                    skipNewlines()
                }
                expectSymbol("]")
                KCall(KName("listOf", pos), elements, null, pos)
            }
            checkSymbol("::") -> {
                advance()
                val name = expectIdent("callable reference").text
                KName("::$name", pos)
            }
            checkIdent("true") -> {
                advance()
                KLit(KValue.KBool(true), pos)
            }
            checkIdent("false") -> {
                advance()
                KLit(KValue.KBool(false), pos)
            }
            checkIdent("null") -> {
                advance()
                KLit(KValue.KNull, pos)
            }
            checkIdent("this") -> {
                advance()
                if (matchSymbol("@")) expectIdent("this label")
                KName("this", pos)
            }
            checkIdent("super") -> {
                advance()
                if (matchSymbol("<")) skipTypeParameters()
                KName("super", pos)
            }
            checkIdent("if") -> parseIf()
            checkIdent("when") -> parseWhen()
            checkIdent("try") -> parseTry()
            checkIdent("throw") -> {
                advance()
                skipNewlines()
                KThrow(parseExpression(), pos)
            }
            checkIdent("object") -> {
                // Object expression `object : Listener { … }`: parse as class
                // decl wrapped in a name the evaluator instantiates.
                val decl = parseClassDecl(emptyList(), emptySet()) as KClassDecl
                KCall(
                    KName("<objectExpr>", pos),
                    listOf(KArg(null, KLit(KValue.KStr(decl.name), pos), false, pos)),
                    null,
                    pos,
                )
                    .also { pendingObjectExprs.add(decl) }
            }
            tok.kind == TokKind.Ident -> {
                advance()
                // Generic call `foo<T>(…)`: type args recorded nowhere, skipped.
                if (checkSymbol("<")) {
                    val saved = index
                    val typeParams = skipTypeParameters()
                    if (typeParams.isEmpty() || !(checkSymbol("(") || checkSymbol("{"))) {
                        index = saved
                    }
                }
                KName(tok.text, pos)
            }
            else -> fail("unexpected token '${tok.text}'")
        }
    }

    /** Object expressions encountered while parsing (evaluator registers them). */
    public val pendingObjectExprs: MutableList<KClassDecl> = ArrayList()

    private fun parseIf(): KExpr {
        val pos = current().pos
        advance() // if
        skipNewlines()
        expectSymbol("(")
        skipNewlines()
        val condition = parseExpression()
        skipNewlines()
        expectSymbol(")")
        val thenBody = parseBody()
        val saved = index
        skipSeparators()
        val elseBody = if (matchIdent("else")) {
            skipNewlines()
            if (checkIdent("if")) listOf(KExprStmt(parseIf(), pos)) else parseBody()
        } else {
            index = saved
            null
        }
        return KIf(condition, thenBody, elseBody, pos)
    }

    private fun parseWhen(): KExpr {
        val pos = current().pos
        advance() // when
        skipNewlines()
        var subject: KExpr? = null
        var subjectName: String? = null
        if (matchSymbol("(")) {
            skipNewlines()
            if (checkIdent("val") || checkIdent("var")) {
                advance()
                subjectName = expectIdent("when subject name").text
                if (matchSymbol(":")) parseType()
                expectSymbol("=")
                skipNewlines()
            }
            subject = parseExpression()
            skipNewlines()
            expectSymbol(")")
        }
        skipNewlines()
        expectSymbol("{")
        val branches = ArrayList<KWhenBranch>()
        skipSeparators()
        while (!checkSymbol("}")) {
            val branchPos = current().pos
            val conditions: List<KWhenCondition>? = if (matchIdent("else")) {
                null
            } else {
                val list = ArrayList<KWhenCondition>()
                while (true) {
                    skipNewlines()
                    when {
                        checkIdent("is") -> {
                            advance()
                            list.add(KWhenCondition.IsType(parseType(), negated = false))
                        }
                        checkSymbol("!") && peekAt(1).text == "is" -> {
                            advance()
                            advance()
                            list.add(KWhenCondition.IsType(parseType(), negated = true))
                        }
                        checkIdent("in") -> {
                            advance()
                            skipNewlines()
                            list.add(KWhenCondition.InRange(parseExpression(), negated = false))
                        }
                        checkSymbol("!") && peekAt(1).text == "in" -> {
                            advance()
                            advance()
                            skipNewlines()
                            list.add(KWhenCondition.InRange(parseExpression(), negated = true))
                        }
                        else -> list.add(KWhenCondition.Value(parseExpression()))
                    }
                    skipNewlines()
                    if (!matchSymbol(",")) break
                }
                list
            }
            skipNewlines()
            expectSymbol("->")
            skipNewlines()
            val body = if (checkSymbol("{")) parseBlock() else listOf(parseStatement())
            branches.add(KWhenBranch(conditions, body, branchPos))
            skipSeparators()
        }
        expectSymbol("}")
        return KWhen(subject, subjectName, branches, pos)
    }

    private fun parseTry(): KExpr {
        val pos = current().pos
        advance() // try
        val body = parseBody()
        val catches = ArrayList<KCatch>()
        var finallyBody: List<KStmt>? = null
        while (true) {
            val saved = index
            skipSeparators()
            when {
                checkIdent("catch") -> {
                    val catchPos = current().pos
                    advance()
                    skipNewlines()
                    expectSymbol("(")
                    skipNewlines()
                    val name = if (current().kind == TokKind.Ident) advance().text else null
                    var typeName: String? = null
                    if (matchSymbol(":")) typeName = parseType()
                    skipNewlines()
                    expectSymbol(")")
                    catches.add(KCatch(name, typeName, parseBody(), catchPos))
                }
                checkIdent("finally") -> {
                    advance()
                    finallyBody = parseBody()
                }
                else -> {
                    index = saved
                    break
                }
            }
        }
        return KTry(body, catches, finallyBody, pos)
    }

    private fun parseNumber(text: String, pos: KPos): KValue {
        val clean = text.replace("_", "")
        return try {
            when {
                clean.startsWith("0x") || clean.startsWith("0X") ->
                    KValue.KInt(clean.drop(2).removeSuffix("L").removeSuffix("l").toLong(16))
                clean.startsWith("0b") || clean.startsWith("0B") ->
                    KValue.KInt(clean.drop(2).removeSuffix("L").removeSuffix("l").toLong(2))
                clean.endsWith("f") || clean.endsWith("F") ->
                    KValue.KDouble(clean.dropLast(1).toDouble(), isFloat = true)
                clean.endsWith("L") || clean.endsWith("l") ->
                    KValue.KInt(clean.dropLast(1).toLong(), isLong = true)
                clean.contains('.') || clean.contains('e') || clean.contains('E') ->
                    KValue.KDouble(clean.toDouble())
                else -> {
                    val value = clean.toLong()
                    KValue.KInt(value, isLong = value > Int.MAX_VALUE || value < Int.MIN_VALUE)
                }
            }
        } catch (e: NumberFormatException) {
            throw KParseException("bad number literal '$text'", pos.line, pos.column)
        }
    }

    private fun decodeChar(text: String, pos: KPos): Char {
        if (text.length == 1) return text[0]
        if (text.startsWith("\\u") && text.length == 6) {
            return text.drop(2).toIntOrNull(16)?.toChar()
                ?: throw KParseException("bad char literal", pos.line, pos.column)
        }
        return when (text) {
            "\\n" -> '\n'
            "\\t" -> '\t'
            "\\r" -> '\r'
            "\\\\" -> '\\'
            "\\'" -> '\''
            "\\\"" -> '"'
            "\\$" -> '$'
            else -> throw KParseException("bad char literal '$text'", pos.line, pos.column)
        }
    }

    private companion object {
        val MODIFIERS = setOf(
            "public", "private", "protected", "internal", "open", "final", "abstract",
            "override", "lateinit", "const", "data", "sealed", "enum", "value",
            "annotation", "inner", "companion", "suspend", "inline", "noinline",
            "crossinline", "reified", "operator", "infix", "external", "tailrec",
            "vararg", "expect", "actual",
        )
        val STATEMENT_KEYWORDS = setOf(
            "fun", "val", "var", "class", "interface", "object", "return", "for",
            "while", "do", "if", "when", "try", "break", "continue", "throw",
        )
        val ASSIGN_OPS = setOf("=", "+=", "-=", "*=", "/=", "%=")
        val INFIX_OPS = setOf("to", "until", "downTo", "step", "shl", "shr", "ushr", "and", "or", "xor")
        val TYPE_PARAM_KEYWORDS = setOf("in", "out", "reified")
        val CONTEXTUAL_MODIFIERS = setOf(
            "data", "sealed", "enum", "value", "annotation", "inner",
            "companion", "const", "lateinit", "override", "open", "final",
            "abstract", "expect", "actual",
        )
        val DECLARATION_STARTERS = setOf(
            "class",
            "interface",
            "object",
            "fun",
            "val",
            "var",
            "constructor",
        )
    }
}
