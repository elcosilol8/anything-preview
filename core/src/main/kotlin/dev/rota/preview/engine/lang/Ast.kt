package dev.rota.preview.engine.lang

/**
 * AST of the bounded Kotlin dialect. Every node carries a [LangSpan] so
 * runtime failures point at the offending source, never at the engine.
 */

/** A parsed type reference: `List<String>?`, `Map<K, V>`, `(Int) -> Unit`. */
public data class TypeRef(
    public val name: String,
    public val args: List<TypeRef> = emptyList(),
    public val nullable: Boolean = false,
    public val receiver: TypeRef? = null,
    public val params: List<TypeRef>? = null,
    public val returnType: TypeRef? = null,
) {
    public val isFunction: Boolean get() = params != null

    public fun render(): String {
        val base = when {
            isFunction -> {
                val recv = receiver?.let { "${it.render()}." } ?: ""
                val ps = params.orEmpty().joinToString(", ") { it.render() }
                "$recv($ps) -> ${returnType?.render() ?: "Unit"}"
            }
            args.isEmpty() -> name
            else -> "$name<${args.joinToString(", ") { it.render() }}>"
        }
        return if (nullable) "$base?" else base
    }

    public companion object {
        public val ANY: TypeRef = TypeRef("Any")
        public val UNIT: TypeRef = TypeRef("Unit")
        public val NOTHING: TypeRef = TypeRef("Nothing")
    }
}

public data class Param(
    public val name: String,
    public val type: TypeRef?,
    public val default: Expr?,
    public val isVararg: Boolean = false,
    public val isProperty: Boolean = false,
    public val mutableProperty: Boolean = false,
    public val span: LangSpan = LangSpan.NONE,
)

public data class TypeParam(
    public val name: String,
    public val bound: TypeRef? = null,
    public val variance: String? = null,
)

public sealed interface Expr {
    public val span: LangSpan
}

public data class IntLit(public val value: Long, public val isLong: Boolean, override val span: LangSpan) : Expr

public data class DoubleLit(public val value: Double, public val isFloat: Boolean, override val span: LangSpan) : Expr

public data class BoolLit(public val value: Boolean, override val span: LangSpan) : Expr

public data class CharLit(public val value: Char, override val span: LangSpan) : Expr

public data class NullLit(override val span: LangSpan) : Expr

public sealed interface TemplateSegment {
    public data class Text(public val value: String) : TemplateSegment
    public data class Embedded(public val expr: Expr) : TemplateSegment
}

public data class StringTemplate(
    public val segments: List<TemplateSegment>,
    override val span: LangSpan,
) : Expr

public data class NameExpr(public val name: String, override val span: LangSpan) : Expr

public data class ThisExpr(public val label: String?, override val span: LangSpan) : Expr

public data class SuperExpr(override val span: LangSpan) : Expr

public data class MemberExpr(
    public val receiver: Expr,
    public val name: String,
    public val safe: Boolean,
    override val span: LangSpan,
) : Expr

public data class IndexExpr(
    public val receiver: Expr,
    public val indices: List<Expr>,
    override val span: LangSpan,
) : Expr

public data class CallArg(
    public val name: String?,
    public val expr: Expr,
    public val spread: Boolean = false,
)

public data class CallExpr(
    public val callee: Expr,
    public val args: List<CallArg>,
    public val typeArgs: List<TypeRef> = emptyList(),
    public val safe: Boolean = false,
    override val span: LangSpan,
) : Expr

public data class LambdaExpr(
    public val params: List<Param>?,
    public val body: List<Stmt>,
    override val span: LangSpan,
) : Expr

public data class CallableRefExpr(
    public val receiver: Expr?,
    public val name: String,
    override val span: LangSpan,
) : Expr

public enum class BinaryOp {
    PLUS, MINUS, TIMES, DIV, REM, EQ, NEQ, REF_EQ, REF_NEQ,
    LT, GT, LE, GE, AND, OR, ELVIS, RANGE, RANGE_UNTIL, IN, NOT_IN,
    IS, NOT_IS, AS, AS_SAFE,
}

public data class BinaryExpr(
    public val op: BinaryOp,
    public val left: Expr,
    public val right: Expr,
    public val rightType: TypeRef? = null,
    override val span: LangSpan,
) : Expr

public enum class UnaryOp { NEG, POS, NOT, PRE_INC, PRE_DEC, POST_INC, POST_DEC, NOT_NULL }

public data class UnaryExpr(
    public val op: UnaryOp,
    public val operand: Expr,
    override val span: LangSpan,
) : Expr

public data class IfExpr(
    public val condition: Expr,
    public val thenBranch: List<Stmt>,
    public val elseBranch: List<Stmt>?,
    override val span: LangSpan,
) : Expr

public sealed interface WhenCondition {
    public data class Equals(public val expr: Expr) : WhenCondition
    public data class In(public val expr: Expr, public val negated: Boolean) : WhenCondition
    public data class Is(public val type: TypeRef, public val negated: Boolean) : WhenCondition
}

public data class WhenBranch(
    public val conditions: List<WhenCondition>?,
    public val body: List<Stmt>,
)

public data class WhenExpr(
    public val subject: Expr?,
    public val subjectName: String?,
    public val branches: List<WhenBranch>,
    override val span: LangSpan,
) : Expr

public data class CatchClause(
    public val name: String,
    public val type: TypeRef?,
    public val body: List<Stmt>,
)

public data class TryExpr(
    public val body: List<Stmt>,
    public val catches: List<CatchClause>,
    public val finallyBody: List<Stmt>?,
    override val span: LangSpan,
) : Expr

public data class ThrowExpr(public val value: Expr, override val span: LangSpan) : Expr

public data class ReturnExpr(
    public val label: String?,
    public val value: Expr?,
    override val span: LangSpan,
) : Expr

public data class BreakExpr(public val label: String?, override val span: LangSpan) : Expr

public data class ContinueExpr(public val label: String?, override val span: LangSpan) : Expr

public data class ObjectExpr(
    public val supertypes: List<SuperType>,
    public val members: List<MemberDecl>,
    override val span: LangSpan,
) : Expr

/** `A::class` — evaluates to a class reference value. */
public data class ClassRefExpr(public val type: TypeRef, override val span: LangSpan) : Expr

public sealed interface Stmt {
    public val span: LangSpan
}

public data class ExprStmt(public val expr: Expr, override val span: LangSpan) : Stmt

public data class LocalDecl(
    public val names: List<String>,
    public val mutable: Boolean,
    public val type: TypeRef?,
    public val initializer: Expr?,
    public val delegate: Expr?,
    override val span: LangSpan,
) : Stmt

public data class AssignStmt(
    public val target: Expr,
    public val op: String,
    public val value: Expr,
    override val span: LangSpan,
) : Stmt

public data class ForStmt(
    public val names: List<String>,
    public val iterable: Expr,
    public val body: List<Stmt>,
    public val label: String?,
    override val span: LangSpan,
) : Stmt

public data class WhileStmt(
    public val condition: Expr,
    public val body: List<Stmt>,
    public val doWhile: Boolean,
    public val label: String?,
    override val span: LangSpan,
) : Stmt

public data class LocalFunStmt(public val decl: FunDecl, override val span: LangSpan) : Stmt

public data class LocalClassStmt(public val decl: ClassDecl, override val span: LangSpan) : Stmt

public sealed interface MemberDecl {
    public val span: LangSpan
}

public data class FunDecl(
    public val name: String,
    public val typeParams: List<TypeParam>,
    public val receiver: TypeRef?,
    public val params: List<Param>,
    public val returnType: TypeRef?,
    public val body: List<Stmt>?,
    public val expressionBody: Expr?,
    public val modifiers: Set<String>,
    override val span: LangSpan,
) : MemberDecl {
    public val isOperator: Boolean get() = "operator" in modifiers
    public val isInfix: Boolean get() = "infix" in modifiers
    public val isOverride: Boolean get() = "override" in modifiers
    public val isAbstract: Boolean get() = "abstract" in modifiers || (body == null && expressionBody == null)
}

public data class PropertyDecl(
    public val name: String,
    public val mutable: Boolean,
    public val type: TypeRef?,
    public val receiver: TypeRef?,
    public val initializer: Expr?,
    public val delegate: Expr?,
    public val getter: List<Stmt>?,
    public val getterExpr: Expr?,
    public val setter: List<Stmt>?,
    public val setterParam: String?,
    public val modifiers: Set<String>,
    override val span: LangSpan,
) : MemberDecl

public data class InitBlock(public val body: List<Stmt>, override val span: LangSpan) : MemberDecl

public data class SecondaryCtor(
    public val params: List<Param>,
    public val delegationArgs: List<CallArg>,
    public val body: List<Stmt>,
    override val span: LangSpan,
) : MemberDecl

public data class SuperType(
    public val type: TypeRef,
    public val ctorArgs: List<CallArg>?,
    public val delegate: Expr?,
)

public enum class ClassKind { CLASS, DATA, INTERFACE, OBJECT, ENUM, SEALED, VALUE, ANNOTATION }

public data class EnumEntry(
    public val name: String,
    public val args: List<CallArg>,
    public val members: List<MemberDecl>,
)

public data class ClassDecl(
    public val name: String,
    public val kind: ClassKind,
    public val typeParams: List<TypeParam>,
    public val ctorParams: List<Param>,
    public val supertypes: List<SuperType>,
    public val members: List<MemberDecl>,
    public val enumEntries: List<EnumEntry>,
    public val modifiers: Set<String>,
    override val span: LangSpan,
) : MemberDecl {
    public val isOpen: Boolean
        get() = "open" in modifiers || "abstract" in modifiers ||
            kind == ClassKind.INTERFACE || kind == ClassKind.SEALED
}

public data class ImportDecl(
    public val path: String,
    public val alias: String?,
    public val star: Boolean,
) {
    public val simpleName: String get() = alias ?: path.substringAfterLast('.')
}

public data class LangFile(
    public val name: String,
    public val packageName: String,
    public val imports: List<ImportDecl>,
    public val declarations: List<MemberDecl>,
)
