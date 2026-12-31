package dev.rota.preview.engine.lang

/**
 * Lexical scopes. A slot may be backed by a delegate value (`by lazy { }`,
 * `by observable(...)`, `by map`), in which case reads and writes route
 * through the delegate's `getValue`/`setValue` operators, exactly as
 * Kotlin compiles them.
 */
public class Slot(
    public var value: Value,
    public val mutable: Boolean,
    public val type: TypeRef? = null,
    public val delegate: Value? = null,
    public val owner: Value? = null,
    public val propertyName: String = "",
)

public class Env(
    public val parent: Env? = null,
) {
    internal val slots: MutableMap<String, Slot> = mutableMapOf()

    /** The implicit receiver (`this`) visible in this scope, if any. */
    public var receiver: Value? = null
        internal set

    /** Label of the enclosing lambda/function for `return@label`. */
    public var label: String? = null
        internal set

    /** File the code in this scope was declared in (import resolution). */
    public var file: LangFile? = null
        internal set

    public fun child(): Env {
        val env = Env(this)
        env.receiver = receiver
        env.label = label
        env.file = file
        return env
    }

    public fun withReceiver(receiver: Value?, label: String? = this.label): Env {
        val env = Env(this)
        env.receiver = receiver
        env.label = label
        env.file = file
        return env
    }

    public fun define(name: String, value: Value, mutable: Boolean, type: TypeRef? = null): Slot {
        val slot = Slot(value, mutable, type)
        slots[name] = slot
        return slot
    }

    public fun defineDelegated(
        name: String,
        delegate: Value,
        mutable: Boolean,
        type: TypeRef?,
        owner: Value?,
    ): Slot {
        val slot = Slot(VUnit, mutable, type, delegate, owner, name)
        slots[name] = slot
        return slot
    }

    public fun lookup(name: String): Slot? = slots[name] ?: parent?.lookup(name)

    public fun receiverInScope(): Value? = receiver ?: parent?.receiverInScope()

    public fun root(): Env = parent?.root() ?: this

    public fun names(): Set<String> {
        val out = mutableSetOf<String>()
        var env: Env? = this
        while (env != null) {
            out += env.slots.keys
            env = env.parent
        }
        return out
    }
}

/** Control-flow signals; never visible to interpreted code. */
internal class ReturnSignal(val label: String?, val value: Value) : RuntimeException()

internal class BreakSignal(val label: String?) : RuntimeException()

internal class ContinueSignal(val label: String?) : RuntimeException()
