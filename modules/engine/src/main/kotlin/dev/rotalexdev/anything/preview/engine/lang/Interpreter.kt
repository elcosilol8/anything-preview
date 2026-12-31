package dev.rotalexdev.anything.preview.engine.lang

/**
 * The bounded Kotlin interpreter (proposal 5). It executes real user code:
 * classes/objects/data classes/enums/interfaces with inheritance and
 * interface delegation, generics (checked against observed values),
 * delegates, receiver lambdas, overload resolution by arity and argument
 * types, null-safety, destructuring, user extensions and operators, and
 * multi-file programs with packages and imports.
 *
 * It is deliberately not a Kotlin compiler: no type inference beyond what
 * values prove, no coroutines, no reflection beyond `::class` names.
 * Unsupported constructs fail with a spanned [LangRuntimeException],
 * never with a silent wrong answer.
 */
public class Interpreter {
    internal val classes: MutableMap<String, LangClass> = mutableMapOf()
    internal val classesBySimpleName: MutableMap<String, MutableList<LangClass>> = mutableMapOf()
    internal val topFunctions: MutableList<TopFunction> = mutableListOf()
    internal val topProperties: MutableList<TopProperty> = mutableListOf()
    internal val typeAliases: MutableMap<String, TypeRef> = mutableMapOf()

    /** Lines written by interpreted `println`, for preview diagnostics. */
    public val output: MutableList<String> = mutableListOf()

    /** Host hook for `println`; defaults to capturing into [output]. */
    public var printSink: (String) -> Unit = { output += it }

    internal var steps: Long = 0
    internal var stepLimit: Long = DEFAULT_STEP_LIMIT

    init {
        for (klass in nativeClasses()) registerClass(klass)
    }

    public fun load(fileName: String, source: String): LangFile {
        val file = LangParser(LangLexer(source, fileName).tokenize(), fileName).parseFile()
        registerFile(file)
        return file
    }

    public fun loadAll(sources: Map<String, String>) {
        for ((name, source) in sources) load(name, source)
    }

    private fun registerFile(file: LangFile) {
        for (decl in file.declarations) {
            when (decl) {
                is ClassDecl -> registerClass(LangClass(decl.name, file.packageName, decl.kind, decl, file))
                is FunDecl -> topFunctions += TopFunction(decl, file)
                is PropertyDecl -> registerTopProperty(decl, file)
                else -> Unit
            }
        }
    }

    private fun registerTopProperty(decl: PropertyDecl, file: LangFile) {
        if ("typealias" in decl.modifiers) {
            typeAliases[decl.name.removePrefix("typealias:")] = decl.type ?: TypeRef.ANY
        } else {
            topProperties += TopProperty(decl, file)
        }
    }

    internal fun registerClass(klass: LangClass) {
        classes[klass.qualifiedName] = klass
        classesBySimpleName.getOrPut(klass.name) { mutableListOf() } += klass
        val decl = klass.decl ?: return
        for (member in decl.members) {
            if (member is ClassDecl) {
                registerClass(
                    LangClass(member.name, klass.packageName, member.kind, member, klass.file, outer = klass),
                )
            }
        }
    }

    /** Resolves a class by simple or qualified name honouring [fromFile] imports. */
    public fun resolveClass(name: String, fromFile: LangFile?): LangClass? {
        classes[name]?.let { return it }
        val alias = typeAliases[name]
        if (alias != null) return resolveClass(alias.name, fromFile)
        val candidates = classesBySimpleName[name.substringAfterLast('.')] ?: return null
        if (candidates.size == 1) return candidates.single()
        if (fromFile != null) {
            candidates.firstOrNull { it.packageName == fromFile.packageName }?.let { return it }
            for (import in fromFile.imports) {
                if (import.star) {
                    candidates.firstOrNull { it.packageName == import.path }?.let { return it }
                } else if (import.simpleName == name) {
                    candidates.firstOrNull { it.qualifiedName == import.path }?.let { return it }
                }
            }
        }
        return candidates.firstOrNull { it.packageName == "kotlin" } ?: candidates.first()
    }

    internal fun visibleFunctions(name: String, fromFile: LangFile?): List<TopFunction> {
        val named = topFunctions.filter { it.decl.name == name && it.decl.receiver == null }
        if (fromFile == null) return named
        return named.filter { fn ->
            fn.file === fromFile ||
                fn.file.packageName == fromFile.packageName ||
                fromFile.imports.any { import ->
                    (import.star && import.path == fn.file.packageName) ||
                        (
                            !import.star &&
                                import.simpleName == name &&
                                import.path == qualified(fn.file.packageName, name)
                            )
                }
        }
    }

    internal fun extensionFunctions(name: String, fromFile: LangFile?): List<TopFunction> {
        val named = topFunctions.filter { it.decl.name == name && it.decl.receiver != null }
        if (fromFile == null) return named
        return named.filter { fn ->
            fn.file === fromFile ||
                fn.file.packageName == fromFile.packageName ||
                fromFile.imports.any { import ->
                    (import.star && import.path == fn.file.packageName) ||
                        (!import.star && import.simpleName == name)
                }
        }
    }

    internal fun extensionProperties(name: String, fromFile: LangFile?): List<TopProperty> =
        topProperties.filter { it.decl.name == name && it.decl.receiver != null }

    private fun qualified(packageName: String, name: String): String =
        if (packageName.isEmpty()) name else "$packageName.$name"

    /** Calls a top-level function by name; the main entry point for hosts. */
    public fun callMain(name: String = "main", args: List<Value> = emptyList()): Value {
        val candidates = topFunctions.filter { it.decl.name == name && it.decl.receiver == null }
        if (candidates.isEmpty()) throw LangRuntimeException("no top-level function '$name'")
        val evaluated = args.map { EvaluatedArg(null, it, false) }
        val picked = pickOverload(
            candidates.map { it.decl },
            evaluated,
            LangSpan.NONE,
            name,
        )
        val fn = candidates.first { it.decl === picked }
        return invokeFunction(fn.decl, null, evaluated, globalEnv(fn.file), fn.file, null, LangSpan.NONE)
    }

    /** Evaluates a single expression in a fresh scope (REPL/preview probe). */
    public fun evaluate(source: String, file: LangFile? = null): Value {
        val parser = LangParser(LangLexer(source, "<eval>").tokenize(), "<eval>")
        parser.skipNewlines()
        val expr = parser.parseExpression()
        return eval(expr, globalEnv(file))
    }

    /** Runs statements (a script body) and returns the last value. */
    public fun runScript(source: String, file: LangFile? = null): Value {
        val parser = LangParser(LangLexer(source, "<script>").tokenize(), "<script>")
        val body = parser.parseBlockBody()
        return execBlock(body, globalEnv(file))
    }

    internal fun globalEnv(file: LangFile?): Env {
        val env = Env()
        env.file = file
        return env
    }

    internal fun tick(span: LangSpan) {
        steps++
        if (steps > stepLimit) {
            throw LangRuntimeException("step limit $stepLimit exceeded (possible infinite loop)", span)
        }
    }

    public companion object {
        public const val DEFAULT_STEP_LIMIT: Long = 20_000_000L
    }
}

internal data class EvaluatedArg(val name: String?, val value: Value, val spread: Boolean)
