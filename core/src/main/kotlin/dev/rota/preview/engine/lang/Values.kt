package dev.rota.preview.engine.lang

/**
 * Runtime values of the interpreted language. Numbers keep their Kotlin
 * width (Int/Long/Float/Double are distinct, as overload resolution and
 * `is` checks depend on it). Collections wrap real Kotlin collections so
 * stdlib behaviour (iteration order, equality) matches by construction.
 */
public sealed interface Value {
    public val typeName: String
}

public data class VInt(public val value: Int) : Value {
    override val typeName: String get() = "Int"
}

public data class VLong(public val value: Long) : Value {
    override val typeName: String get() = "Long"
}

public data class VDouble(public val value: Double) : Value {
    override val typeName: String get() = "Double"
}

public data class VFloat(public val value: Float) : Value {
    override val typeName: String get() = "Float"
}

public data class VBool(public val value: Boolean) : Value {
    override val typeName: String get() = "Boolean"
}

public data class VChar(public val value: Char) : Value {
    override val typeName: String get() = "Char"
}

public data class VString(public val value: String) : Value {
    override val typeName: String get() = "String"
}

public data object VNull : Value {
    override val typeName: String get() = "Nothing?"
}

public data object VUnit : Value {
    override val typeName: String get() = "Unit"
}

public class VList(
    public val items: MutableList<Value>,
    public val mutable: Boolean = true,
) : Value {
    override val typeName: String get() = if (mutable) "MutableList" else "List"
    override fun equals(other: Any?): Boolean = other is VList && items == other.items
    override fun hashCode(): Int = items.hashCode()
    override fun toString(): String = renderValue(this)
}

public class VSet(
    public val items: MutableSet<Value>,
    public val mutable: Boolean = true,
) : Value {
    override val typeName: String get() = if (mutable) "MutableSet" else "Set"
    override fun equals(other: Any?): Boolean = other is VSet && items == other.items
    override fun hashCode(): Int = items.hashCode()
    override fun toString(): String = renderValue(this)
}

public class VMap(
    public val entries: MutableMap<Value, Value>,
    public val mutable: Boolean = true,
) : Value {
    override val typeName: String get() = if (mutable) "MutableMap" else "Map"
    override fun equals(other: Any?): Boolean = other is VMap && entries == other.entries
    override fun hashCode(): Int = entries.hashCode()
    override fun toString(): String = renderValue(this)
}

public class VArray(public val items: MutableList<Value>) : Value {
    override val typeName: String get() = "Array"
    override fun toString(): String = renderValue(this)
}

public data class VRange(
    public val start: Long,
    public val endInclusive: Long,
    public val step: Long = 1L,
    public val charRange: Boolean = false,
) : Value {
    override val typeName: String get() = if (charRange) "CharRange" else "IntRange"

    public fun contains(value: Long): Boolean {
        if (step > 0) {
            if (value < start || value > endInclusive) return false
            return (value - start) % step == 0L
        }
        if (value > start || value < endInclusive) return false
        return (start - value) % (-step) == 0L
    }

    public fun toList(): List<Long> {
        val out = mutableListOf<Long>()
        var current = start
        if (step > 0) {
            while (current <= endInclusive) {
                out += current
                if (current > endInclusive - step) break
                current += step
            }
        } else {
            while (current >= endInclusive) {
                out += current
                if (current < endInclusive - step) break
                current += step
            }
        }
        return out
    }

    override fun toString(): String = renderValue(this)
}

/** An instance of a user class (or an anonymous object). */
public class VObject(
    public val klass: LangClass,
    public val fields: MutableMap<String, Value> = mutableMapOf(),
) : Value {
    override val typeName: String get() = klass.name
    override fun toString(): String = renderValue(this)
}

/** A class or object declaration used as a value (`Foo`, `Foo::class`). */
public class VClassRef(public val klass: LangClass) : Value {
    override val typeName: String get() = "KClass"
    override fun toString(): String = "class ${klass.name}"
}

/** A lambda capturing its defining environment and optional receiver. */
public class VLambda(
    public val params: List<Param>?,
    public val body: List<Stmt>,
    public val env: Env,
    public val receiver: Value? = null,
    public val label: String? = null,
) : Value {
    override val typeName: String get() = "Function${params?.size ?: 1}"
    override fun toString(): String = renderValue(this)
}

/** A user function bound to a receiver (or unbound when receiver is null). */
public class VFunction(
    public val decl: FunDecl,
    public val receiver: Value?,
    public val env: Env,
    public val owner: LangClass?,
) : Value {
    override val typeName: String get() = "Function${decl.params.size}"
    override fun toString(): String = "fun ${decl.name}"
}

/** A host-implemented callable: stdlib, delegates, member bridges. */
public class VNative(
    public val name: String,
    public val arity: IntRange,
    public val receiver: Value? = null,
    public val impl: (Interpreter, List<Value>, Map<String, Value>, LangSpan) -> Value,
) : Value {
    override val typeName: String get() = "Function${arity.first}"
    override fun toString(): String = "fun $name"
}

/** Wraps an arbitrary host object exposed to interpreted code. */
public class VHost(
    public val host: Any,
    public val hostTypeName: String,
) : Value {
    override val typeName: String get() = hostTypeName
    override fun equals(other: Any?): Boolean = other is VHost && host == other.host
    override fun hashCode(): Int = host.hashCode()
    override fun toString(): String = host.toString()
}

public fun Value.isNumber(): Boolean =
    this is VInt || this is VLong || this is VDouble || this is VFloat

public fun Value.asDouble(): Double = when (this) {
    is VInt -> value.toDouble()
    is VLong -> value.toDouble()
    is VDouble -> value
    is VFloat -> value.toDouble()
    is VChar -> value.code.toDouble()
    else -> throw LangRuntimeException("expected number, got $typeName")
}

public fun Value.asLong(): Long = when (this) {
    is VInt -> value.toLong()
    is VLong -> value
    is VChar -> value.code.toLong()
    else -> throw LangRuntimeException("expected integer, got $typeName")
}

public fun Value.truthy(span: LangSpan): Boolean = when (this) {
    is VBool -> value
    else -> throw LangRuntimeException("expected Boolean, got $typeName", span)
}

/** Kotlin-style `toString` rendering used by templates and `println`. */
public fun renderValue(value: Value): String = when (value) {
    is VNull -> "null"
    is VUnit -> "kotlin.Unit"
    is VInt -> value.value.toString()
    is VLong -> value.value.toString()
    is VDouble -> value.value.toString()
    is VFloat -> value.value.toString()
    is VBool -> value.value.toString()
    is VChar -> value.value.toString()
    is VString -> value.value
    is VList -> value.items.joinToString(", ", "[", "]") { renderValue(it) }
    is VSet -> value.items.joinToString(", ", "[", "]") { renderValue(it) }
    is VMap -> value.entries.entries.joinToString(", ", "{", "}") {
        "${renderValue(it.key)}=${renderValue(it.value)}"
    }
    is VArray -> value.items.joinToString(", ", "[", "]") { renderValue(it) }
    is VRange -> renderRange(value)
    is VObject -> renderObject(value)
    is VClassRef -> "class ${value.klass.name}"
    is VLambda -> "{...}"
    is VFunction -> "fun ${value.decl.name}"
    is VNative -> "fun ${value.name}"
    is VHost -> value.host.toString()
}

private fun renderRange(range: VRange): String {
    if (range.charRange) {
        val base = "${range.start.toInt().toChar()}..${range.endInclusive.toInt().toChar()}"
        return if (range.step == 1L) base else "$base step ${range.step}"
    }
    val base = "${range.start}..${range.endInclusive}"
    return if (range.step == 1L) base else "$base step ${range.step}"
}

private fun renderObject(obj: VObject): String {
    val klass = obj.klass
    if (klass.kind == ClassKind.ENUM) {
        val name = (obj.fields["name"] as? VString)?.value ?: klass.name
        return name
    }
    if (klass.kind == ClassKind.DATA || klass.kind == ClassKind.VALUE) {
        val props = klass.ctorParams.filter { it.isProperty }.map { it.name }
        val rendered = props.joinToString(", ") { "$it=${renderValue(obj.fields[it] ?: VNull)}" }
        return "${klass.name}($rendered)"
    }
    return "${klass.name}@${Integer.toHexString(System.identityHashCode(obj))}"
}

/** Structural equality as Kotlin `==` defines it for these values. */
public fun valuesEqual(left: Value, right: Value): Boolean {
    if (left === right) return true
    if (left is VNull || right is VNull) return left === right
    if (left.isNumber() && right.isNumber()) return numericEqual(left, right)
    if (left is VObject && right is VObject) return objectsEqual(left, right)
    return left == right
}

private fun numericEqual(left: Value, right: Value): Boolean {
    val floating = left is VDouble || left is VFloat || right is VDouble || right is VFloat
    return if (floating) left.asDouble() == right.asDouble() else left.asLong() == right.asLong()
}

private fun objectsEqual(left: VObject, right: VObject): Boolean {
    if (left.klass !== right.klass) return false
    if (left.klass.kind != ClassKind.DATA && left.klass.kind != ClassKind.VALUE) return false
    val props = left.klass.ctorParams.filter { it.isProperty }.map { it.name }
    return props.all { valuesEqual(left.fields[it] ?: VNull, right.fields[it] ?: VNull) }
}

public fun valueHash(value: Value): Int = when (value) {
    is VNull -> 0
    is VInt -> value.value
    is VLong -> value.value.hashCode()
    is VDouble -> value.value.hashCode()
    is VFloat -> value.value.hashCode()
    is VBool -> value.value.hashCode()
    is VChar -> value.value.hashCode()
    is VString -> value.value.hashCode()
    is VList -> value.items.fold(1) { acc, item -> 31 * acc + valueHash(item) }
    is VSet -> value.items.sumOf { valueHash(it) }
    is VMap -> value.entries.entries.sumOf { valueHash(it.key) xor valueHash(it.value) }
    is VObject -> objectHash(value)
    else -> System.identityHashCode(value)
}

private fun objectHash(obj: VObject): Int {
    if (obj.klass.kind != ClassKind.DATA && obj.klass.kind != ClassKind.VALUE) {
        return System.identityHashCode(obj)
    }
    val props = obj.klass.ctorParams.filter { it.isProperty }.map { it.name }
    return props.fold(0) { acc, name -> 31 * acc + valueHash(obj.fields[name] ?: VNull) }
}
