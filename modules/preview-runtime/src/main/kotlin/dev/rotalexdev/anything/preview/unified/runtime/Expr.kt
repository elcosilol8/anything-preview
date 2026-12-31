package dev.rotalexdev.anything.preview.unified.runtime

/**
 * Expression AST for the unified runtime: small, closed and frontend-free.
 *
 * This is intentionally *not* a programming language — no statements, no
 * classes, no mutation of collections. It covers what preview sources need
 * to compute props: literals, variables, arithmetic/logic, conditionals,
 * calls into host bindings, list/map literals, indexing, member access,
 * lambdas (for callbacks and list transforms) and `let` for naming an
 * intermediate value. Every node carries an optional [pos] so errors point
 * at source; programmatically built ASTs may leave it null.
 */
public sealed interface Expr {
    public val pos: SourcePos?

    public data class Literal(public val value: Value, override val pos: SourcePos? = null) : Expr

    public data class Var(public val name: String, override val pos: SourcePos? = null) : Expr

    public data class Unary(public val op: UnaryOp, public val operand: Expr, override val pos: SourcePos? = null) :
        Expr

    public data class Binary(
        public val op: BinaryOp,
        public val left: Expr,
        public val right: Expr,
        override val pos: SourcePos? = null,
    ) : Expr

    /** `if (cond) then else otherwise`; the else branch is required in source syntax. */
    public data class If(
        public val condition: Expr,
        public val thenBranch: Expr,
        public val elseBranch: Expr,
        override val pos: SourcePos? = null,
    ) : Expr

    /** Call of any expression evaluating to [Value.Func] (host fn, lambda, member). */
    public data class Call(public val callee: Expr, public val args: List<Expr>, override val pos: SourcePos? = null) :
        Expr

    /** `target[index]`: list/string by integral Num, map by Str. */
    public data class Index(public val target: Expr, public val index: Expr, override val pos: SourcePos? = null) :
        Expr

    /** `target.name`: map entry or host-object member. */
    public data class Member(public val target: Expr, public val name: String, override val pos: SourcePos? = null) :
        Expr

    public data class ListLit(public val items: List<Expr>, override val pos: SourcePos? = null) : Expr

    /** Keys are literal strings (identifier or quoted in source). */
    public data class MapLit(public val entries: List<Pair<String, Expr>>, override val pos: SourcePos? = null) : Expr

    /** `fn(x, y) => body`; captures its defining environment (lexical closure). */
    public data class Lambda(
        public val params: List<String>,
        public val body: Expr,
        override val pos: SourcePos? = null,
    ) : Expr

    /**
     * `let name = value in body` — binds [name] for [body] only.
     * With [recursive] (`letrec`), a lambda value can refer to its own name,
     * which is how bounded recursion is written; the [Budget] bounds it.
     */
    public data class Let(
        public val name: String,
        public val value: Expr,
        public val body: Expr,
        public val recursive: Boolean = false,
        override val pos: SourcePos? = null,
    ) : Expr
}

public enum class UnaryOp(public val symbol: String) {
    NEGATE("-"),
    NOT("!"),
}

public enum class BinaryOp(public val symbol: String) {
    ADD("+"),
    SUBTRACT("-"),
    MULTIPLY("*"),
    DIVIDE("/"),
    MODULO("%"),
    EQUAL("=="),
    NOT_EQUAL("!="),
    LESS("<"),
    LESS_EQUAL("<="),
    GREATER(">"),
    GREATER_EQUAL(">="),
    AND("&&"),
    OR("||"),

    /** `x in list` / `key in map` / `sub in string`. */
    IN("in"),
}
