package dev.rotalexdev.anything.preview.compose

/**
 * AST for the preview subset. Deliberately much smaller than Kotlin's:
 * only what a Compose preview snippet plausibly contains. Anything else
 * is a [ParseException] with a span, never a silent mis-parse.
 */

public sealed interface Expr {
    public val span: SourceSpan
}

public sealed interface LiteralValue {
    public data class Str(public val value: String) : LiteralValue
    public data class Num(public val value: Double, public val isInteger: Boolean) : LiteralValue
    public data class Bool(public val value: Boolean) : LiteralValue
    public data object Null : LiteralValue
    public data object UnitLit : LiteralValue
}

public data class LiteralExpr(public val value: LiteralValue, override val span: SourceSpan) : Expr

public sealed interface TemplatePart {
    public data class Text(public val value: String) : TemplatePart
    public data class Embedded(public val expr: Expr) : TemplatePart
}

public data class TemplateExpr(public val parts: List<TemplatePart>, override val span: SourceSpan) : Expr

public data class NameExpr(public val name: String, override val span: SourceSpan) : Expr

public data class MemberExpr(
    public val receiver: Expr,
    public val name: String,
    public val safe: Boolean = false,
    override val span: SourceSpan,
) : Expr

public data class IndexExpr(public val receiver: Expr, public val index: Expr, override val span: SourceSpan) : Expr

public data class Argument(public val name: String?, public val expr: Expr, public val span: SourceSpan)

public data class LambdaExpr(
    /** Explicit parameter names; empty + [implicitIt] means `{ … it … }`. */
    public val params: List<String>,
    public val implicitIt: Boolean,
    public val body: List<Stmt>,
    override val span: SourceSpan,
) : Expr

public data class CallExpr(
    public val callee: Expr,
    public val args: List<Argument>,
    public val trailingLambda: LambdaExpr? = null,
    override val span: SourceSpan,
) : Expr {
    /** All arguments with the trailing lambda folded in as the last one. */
    public fun allArgs(): List<Argument> =
        if (trailingLambda == null) args else args + Argument(null, trailingLambda, trailingLambda.span)
}

public enum class BinaryOp(val symbol: String) {
    Or("||"),
    And("&&"),
    Eq("=="),
    NotEq("!="),
    Lt("<"),
    Gt(">"),
    LtEq("<="),
    GtEq(">="),
    In("in"),
    NotIn("!in"),
    Is("is"),
    NotIs("!is"),
    RangeTo(".."),
    RangeUntil("..<"),
    Elvis("?:"),
    Add("+"),
    Sub("-"),
    Mul("*"),
    Div("/"),
    Mod("%"),

    /** Named infix call: `1 until 5`, `5 downTo 1`, `1 to "a"`. */
    Infix("infix"),
}

public data class BinaryExpr(
    public val op: BinaryOp,
    /** Only for [BinaryOp.Infix]: the infix function name. */
    public val infixName: String?,
    public val left: Expr,
    public val right: Expr,
    override val span: SourceSpan,
) : Expr

public data class UnaryExpr(
    public val op: String,
    public val expr: Expr,
    public val postfix: Boolean = false,
    override val span: SourceSpan,
) : Expr

public data class IfExpr(
    public val condition: Expr,
    public val thenBody: List<Stmt>,
    public val elseBody: List<Stmt>?,
    override val span: SourceSpan,
) : Expr

public data class WhenBranch(
    /** `null` means the `else` branch. */
    public val conditions: List<Expr>?,
    public val body: List<Stmt>,
    public val span: SourceSpan,
)

public data class WhenExpr(
    public val subject: Expr?,
    public val branches: List<WhenBranch>,
    override val span: SourceSpan,
) : Expr

/** `[a, b]` — only reached via `listOf`-style calls in real Kotlin, kept for leniency. */
public data class ListExpr(public val elements: List<Expr>, override val span: SourceSpan) : Expr

/** One `catch (name: Type) { … }` clause of a [TryExpr]. */
public data class CatchClause(public val name: String?, public val body: List<Stmt>, public val span: SourceSpan)

/**
 * `try { … } catch (e: Exception) { … } finally { … }` as an expression.
 * Only preview evaluation errors are catchable; budget/depth/node-limit
 * failures always propagate (they are the preview's safety rails).
 */
public data class TryExpr(
    public val body: List<Stmt>,
    public val catches: List<CatchClause>,
    public val finallyBody: List<Stmt>?,
    override val span: SourceSpan,
) : Expr

// ---------------------------------------------------------------------------
// Statements
// ---------------------------------------------------------------------------

public sealed interface Stmt {
    public val span: SourceSpan
}

public data class ValDeclStmt(
    public val name: String,
    public val mutable: Boolean,
    /** `val x by remember { … }` — the delegate expression, if any. */
    public val delegate: Expr?,
    public val initializer: Expr?,
    override val span: SourceSpan,
    /** `val (a, b) = …` — destructured names; empty for a plain declaration. */
    public val destructured: List<String> = emptyList(),
) : Stmt

public data class AssignStmt(
    public val target: Expr,
    /** `=`, `+=`, `-=`, `*=`, `/=`, `%=`. */
    public val op: String,
    public val value: Expr,
    override val span: SourceSpan,
) : Stmt

public data class ExprStmt(public val expr: Expr, override val span: SourceSpan) : Stmt

public data class ReturnStmt(public val expr: Expr?, override val span: SourceSpan) : Stmt

public data class ForStmt(
    public val variable: String,
    public val iterable: Expr,
    public val body: List<Stmt>,
    override val span: SourceSpan,
    /** `for ((key, value) in map)` — second destructured name, if any. */
    public val secondVariable: String? = null,
) : Stmt

/**
 * A local `data class Point(val x: Int, val y: Int = 0)` (plain `class`
 * with constructor properties is accepted the same way). Only the
 * primary-constructor properties are modelled: instances carry them as
 * fields, `copy(...)` and destructuring work, but class-body members
 * are not evaluated ([hasBody] records that one was written).
 */
public data class ClassDeclStmt(
    public val name: String,
    public val properties: List<FunctionParam>,
    public val isData: Boolean,
    public val hasBody: Boolean,
    override val span: SourceSpan,
) : Stmt

public data class WhileStmt(
    public val condition: Expr,
    public val body: List<Stmt>,
    public val doWhile: Boolean = false,
    override val span: SourceSpan,
) : Stmt

public data class BreakStmt(override val span: SourceSpan) : Stmt
public data class ContinueStmt(override val span: SourceSpan) : Stmt

public data class FunctionParam(public val name: String, public val defaultValue: Expr?, public val span: SourceSpan)

public data class FunDeclStmt(
    public val name: String,
    public val params: List<FunctionParam>,
    public val body: List<Stmt>,
    /** Annotation simple names seen before `fun`, e.g. `Composable`, `Preview`. */
    public val annotations: List<String> = emptyList(),
    /** Expression body `fun f() = Column { … }`, if used. */
    public val expressionBody: Expr? = null,
    override val span: SourceSpan,
) : Stmt

/** A whole parsed snippet: top-level statements plus function declarations. */
public data class Program(public val statements: List<Stmt>) {
    public val functions: List<FunDeclStmt> get() = statements.filterIsInstance<FunDeclStmt>()

    /**
     * Entry-point choice, in order: a `@Preview` function, a function
     * named like a preview/main, then the only function there is.
     */
    public fun entryFunction(): FunDeclStmt? {
        val fns = functions
        return fns.firstOrNull { "Preview" in it.annotations }
            ?: fns.firstOrNull { it.name.contains("Preview") || it.name == "main" || it.name == "Main" }
            ?: fns.singleOrNull()
    }
}
