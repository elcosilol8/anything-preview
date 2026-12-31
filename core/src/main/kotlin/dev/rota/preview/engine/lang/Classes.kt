package dev.rota.preview.engine.lang

/**
 * A resolved class/object/interface/enum declaration. User classes keep
 * their AST; a few stdlib shapes (Pair, Triple, StringBuilder, the
 * exception hierarchy) are native classes with host constructors so
 * interpreted code can instantiate and subclass them uniformly.
 */
public class LangClass(
    public val name: String,
    public val packageName: String,
    public val kind: ClassKind,
    public val decl: ClassDecl?,
    public val file: LangFile?,
    public val outer: LangClass? = null,
) {
    public val qualifiedName: String
        get() = listOf(packageName, outer?.name, name).filter { !it.isNullOrEmpty() }.joinToString(".")

    public val typeParams: List<TypeParam> get() = decl?.typeParams ?: emptyList()
    public val ctorParams: List<Param> get() = decl?.ctorParams ?: nativeCtorParams
    public val members: List<MemberDecl> get() = decl?.members ?: emptyList()
    public val supertypes: List<SuperType> get() = decl?.supertypes ?: emptyList()
    public val modifiers: Set<String> get() = decl?.modifiers ?: emptySet()

    internal var nativeCtorParams: List<Param> = emptyList()
    internal var nativeCtor: ((Interpreter, List<Value>, LangSpan) -> Value)? = null
    internal var nativeSuperName: String? = null

    /** Singleton instance for `object` declarations, created lazily. */
    internal var objectInstance: VObject? = null

    /** Enum entry instances by name, created on first access. */
    internal var enumInstances: Map<String, VObject>? = null

    public fun ownFunctions(name: String): List<FunDecl> =
        members.filterIsInstance<FunDecl>().filter { it.name == name && it.receiver == null }

    public fun ownProperty(name: String): PropertyDecl? =
        members.filterIsInstance<PropertyDecl>().firstOrNull { it.name == name && it.receiver == null }

    public fun nestedClass(name: String): ClassDecl? =
        members.filterIsInstance<ClassDecl>().firstOrNull { it.name == name }

    public fun companion(): ClassDecl? =
        members.filterIsInstance<ClassDecl>()
            .firstOrNull { it.kind == ClassKind.OBJECT && "companion" in it.modifiers }

    override fun toString(): String = "class $qualifiedName"
}

/** One top-level (or extension) function plus the file it was declared in. */
internal class TopFunction(
    val decl: FunDecl,
    val file: LangFile,
    val owner: LangClass? = null,
)

/** One top-level property; initialized lazily on first read. */
internal class TopProperty(
    val decl: PropertyDecl,
    val file: LangFile,
) {
    var value: Value? = null
    var delegateValue: Value? = null
    var initializing: Boolean = false
}

internal fun nativeParam(name: String, type: String): Param =
    Param(name, TypeRef(type), null, isProperty = true)

/** Builds the native class table: exceptions, Pair/Triple, builders. */
internal fun nativeClasses(): List<LangClass> {
    val classes = mutableListOf<LangClass>()
    fun add(
        name: String,
        superName: String? = null,
        params: List<Param> = emptyList(),
        ctor: ((Interpreter, List<Value>, LangSpan) -> Value)? = null,
    ): LangClass {
        val klass = LangClass(name, "kotlin", ClassKind.CLASS, null, null)
        klass.nativeSuperName = superName
        klass.nativeCtorParams = params
        klass.nativeCtor = ctor
        classes += klass
        return klass
    }
    add("Any")
    add("Throwable", "Any", listOf(nativeParam("message", "String"))) { _, args, _ ->
        exceptionValue("Throwable", args)
    }
    add("Exception", "Throwable", listOf(nativeParam("message", "String"))) { _, args, _ ->
        exceptionValue("Exception", args)
    }
    for (name in EXCEPTION_NAMES) {
        add(name, "Exception", listOf(nativeParam("message", "String"))) { _, args, _ ->
            exceptionValue(name, args)
        }
    }
    add(
        "Pair",
        "Any",
        listOf(nativeParam("first", "Any"), nativeParam("second", "Any")),
    ) { interp, args, span -> interp.makePair(args, span) }
    add(
        "Triple",
        "Any",
        listOf(
            nativeParam("first", "Any"),
            nativeParam("second", "Any"),
            nativeParam("third", "Any"),
        ),
    ) { interp, args, span -> interp.makeTriple(args, span) }
    add("StringBuilder", "Any", listOf(nativeParam("initial", "String"))) { _, args, _ ->
        VHost(StringBuilder((args.firstOrNull() as? VString)?.value ?: ""), "StringBuilder")
    }
    add("Unit", "Any")
    add("Nothing", "Any")
    return classes
}

internal val EXCEPTION_NAMES: List<String> = listOf(
    "IllegalArgumentException", "IllegalStateException", "NullPointerException",
    "IndexOutOfBoundsException", "NoSuchElementException", "ArithmeticException",
    "ClassCastException", "NumberFormatException", "UnsupportedOperationException",
    "ConcurrentModificationException", "AssertionError",
)

/** Exception instances are objects with message/cause fields. */
internal fun exceptionValue(typeName: String, args: List<Value>): VObject {
    val klass = LangClass(typeName, "kotlin", ClassKind.CLASS, null, null)
    klass.nativeSuperName = if (typeName == "Throwable") "Any" else "Exception"
    val obj = VObject(klass)
    obj.fields["message"] = args.firstOrNull() ?: VNull
    obj.fields["cause"] = args.getOrNull(1) ?: VNull
    return obj
}
