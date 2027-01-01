package dev.rotalexdev.anything.preview.unified.dsl

/**
 * Host-side DSL for configuring a faithful preview runtime session
 * (6A/8B): virtual time, budgets and strictness in one declarative
 * block, shared by every frontend. Kept dependency-free: the DSL builds
 * a plain [RuntimeConfig] value the session constructors consume.
 */

@DslMarker
public annotation class RuntimeDsl

public data class RuntimeConfig(
    public val maxSteps: Long = 1_000_000L,
    public val strictUnknown: Boolean = false,
    public val startTimeMs: Double = 0.0,
    public val inputs: Map<String, Any?> = emptyMap(),
) {
    init {
        require(maxSteps > 0) { "maxSteps must be positive" }
        require(startTimeMs >= 0.0) { "startTimeMs must be >= 0" }
    }
}

@RuntimeDsl
public class RuntimeConfigBuilder {
    public var maxSteps: Long = 1_000_000L
    public var strictUnknown: Boolean = false
    public var startTimeMs: Double = 0.0
    private val inputs = LinkedHashMap<String, Any?>()

    /** Host input for an entry parameter (preview parameter override). */
    public fun input(name: String, value: Any?) {
        inputs[name] = value
    }

    public fun inputs(values: Map<String, Any?>) {
        inputs.putAll(values)
    }

    internal fun build(): RuntimeConfig = RuntimeConfig(
        maxSteps = maxSteps,
        strictUnknown = strictUnknown,
        startTimeMs = startTimeMs,
        inputs = inputs.toMap(),
    )
}

public fun runtimeConfig(block: RuntimeConfigBuilder.() -> Unit): RuntimeConfig =
    RuntimeConfigBuilder().apply(block).build()
