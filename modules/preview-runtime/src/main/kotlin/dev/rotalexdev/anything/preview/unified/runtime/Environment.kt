package dev.rotalexdev.anything.preview.unified.runtime

/**
 * Lexical scope chain for evaluation.
 *
 * Each [Environment] is one scope with an optional [parent]; lookup walks
 * outward, [define] always writes to the current scope (shadowing an outer
 * name is legal and intentional), and [assign] writes to the nearest scope
 * that already defines the name, respecting its mutability. Closures capture
 * the environment they were created in, which is what makes scoping lexical
 * rather than dynamic.
 *
 * Environments are single-evaluation state: create one per evaluation (the
 * evaluator does), do not share one across threads.
 */
public class Environment(public val parent: Environment? = null) {
    private class Slot(var value: Value, val mutable: Boolean)

    private val slots: MutableMap<String, Slot> = LinkedHashMap()

    /** A new empty scope nested inside this one. */
    public fun child(): Environment = Environment(this)

    /** The outermost scope of this chain. */
    public fun root(): Environment = parent?.root() ?: this

    /**
     * Defines [name] in this scope. Redefining a name in the *same* scope
     * replaces it (host bindings install over defaults this way); shadowing
     * a parent scope never touches the parent.
     */
    public fun define(name: String, value: Value, mutable: Boolean = false): Environment {
        require(name.isNotBlank()) { "name must not be blank" }
        slots[name] = Slot(value, mutable)
        return this
    }

    /** Defines every entry of [values] in this scope, in iteration order. */
    public fun defineAll(values: Map<String, Value>, mutable: Boolean = false): Environment {
        for ((name, value) in values) define(name, value, mutable)
        return this
    }

    /** The value bound to [name] in the nearest defining scope, or null. */
    public fun lookupOrNull(name: String): Value? = slots[name]?.value ?: parent?.lookupOrNull(name)

    /** The value bound to [name]; throws [UndefinedNameException] when absent. */
    public fun lookup(name: String, pos: SourcePos? = null): Value =
        lookupOrNull(name) ?: throw UndefinedNameException(name, pos)

    public fun contains(name: String): Boolean = name in slots || (parent?.contains(name) ?: false)

    /** True when [name] is defined in this scope itself, not inherited. */
    public fun definesLocally(name: String): Boolean = name in slots

    /**
     * Assigns to the nearest scope defining [name]. Throws
     * [UndefinedNameException] when no scope defines it and
     * [EvalException] when the binding is immutable — assignment never
     * silently creates a variable.
     */
    public fun assign(name: String, value: Value, pos: SourcePos? = null) {
        val slot = slots[name]
        when {
            slot != null -> {
                if (!slot.mutable) throw EvalException("'$name' is immutable and cannot be assigned", pos)
                slot.value = value
            }
            parent != null -> parent.assign(name, value, pos)
            else -> throw UndefinedNameException(name, pos)
        }
    }

    /** Every visible name, nearest scope first, without duplicates. */
    public fun visibleNames(): Set<String> {
        val names = LinkedHashSet<String>()
        var scope: Environment? = this
        while (scope != null) {
            names.addAll(scope.slots.keys)
            scope = scope.parent
        }
        return names
    }

    /** Flattened view of visible bindings; nearer scopes win. */
    public fun snapshot(): Map<String, Value> {
        val flattened = LinkedHashMap<String, Value>()
        // Walk root-first so nearer definitions overwrite outer ones.
        val chain = generateSequence(this) { it.parent }.toList().asReversed()
        for (scope in chain) {
            for ((name, slot) in scope.slots) flattened[name] = slot.value
        }
        return flattened
    }

    public companion object {
        /** A root scope pre-populated with [values]. */
        public fun of(values: Map<String, Value>): Environment = Environment().defineAll(values)
    }
}
