package dev.rotalexdev.anything.preview.engine.packs

import dev.rotalexdev.anything.preview.engine.a11y.Role
import dev.rotalexdev.anything.preview.engine.a11y.SemanticsNode
import dev.rotalexdev.anything.preview.engine.paint.DisplayListBuilder
import dev.rotalexdev.anything.preview.engine.paint.DrawOp
import dev.rotalexdev.anything.preview.engine.paint.Rect
import dev.rotalexdev.anything.preview.engine.paint.Size

/*
 * Extension SDK (proposal 12): user custom views/composables register as
 * typed components, but every invocation runs inside a sandbox budget:
 * wall-time (injectable clock), emitted op count, semantics node count.
 * Exceptions are contained, repeat offenders are quarantined, and the
 * host always gets a value (placeholder + diagnostic), never a crash.
 */

/** Monotonic millisecond clock; inject a fake in tests. */
public fun interface MillisClock {
    public fun nowMillis(): Long

    public companion object {
        public val SYSTEM: MillisClock = MillisClock { System.nanoTime() / 1_000_000 }
    }
}

public data class SandboxBudget(
    public val maxMillisPerCall: Long = 50,
    public val maxOps: Int = 2_000,
    public val maxSemanticsNodes: Int = 500,
    public val maxConsecutiveFailures: Int = 3,
    public val quarantineMillis: Long = 30_000,
) {
    init {
        require(maxMillisPerCall > 0) { "maxMillisPerCall must be > 0" }
        require(maxOps > 0) { "maxOps must be > 0" }
        require(maxSemanticsNodes > 0) { "maxSemanticsNodes must be > 0" }
        require(maxConsecutiveFailures > 0) { "maxConsecutiveFailures must be > 0" }
        require(quarantineMillis >= 0) { "quarantineMillis must be >= 0" }
    }
}

/** What a custom component author implements. */
public interface CustomComponent {
    public val name: String
    public val props: List<PropSpec> get() = emptyList()
    public val role: Role get() = Role.CUSTOM

    public fun measure(props: Props, constraints: Constraints): Size
    public fun paint(props: Props, bounds: Rect, canvas: DisplayListBuilder)
    public fun semantics(props: Props, bounds: Rect, id: String): SemanticsNode =
        SemanticsNode(id = id, role = role, bounds = bounds)
}

/** Adapter so a classic custom-view style class can join a pack. */
public abstract class CustomViewAdapter(override val name: String, override val props: List<PropSpec> = emptyList()) :
    CustomComponent {
    protected abstract fun onMeasure(props: Props, constraints: Constraints): Size
    protected abstract fun onDraw(props: Props, bounds: Rect, canvas: DisplayListBuilder)

    override fun measure(props: Props, constraints: Constraints): Size = onMeasure(props, constraints)

    override fun paint(props: Props, bounds: Rect, canvas: DisplayListBuilder) {
        onDraw(props, bounds, canvas)
    }
}

public enum class ExtensionHealth { HEALTHY, DEGRADED, QUARANTINED }

public data class ExtensionMetrics(
    public val name: String,
    public val calls: Long,
    public val failures: Long,
    public val budgetViolations: Long,
    public val skippedWhileQuarantined: Long,
    public val totalMillis: Long,
    public val lastError: String?,
    public val health: ExtensionHealth,
)

public sealed interface SandboxedResult<out T> {
    public data class Ok<T>(public val value: T, public val elapsedMillis: Long) : SandboxedResult<T>
    public data class Failed(public val reason: String) : SandboxedResult<Nothing>
    public data class Quarantined(public val retryAfterMillis: Long) : SandboxedResult<Nothing>
}

/**
 * Registry + guarded executor for custom components. Converting to a
 * [ComponentSpec] wraps measure/paint/semantics with the sandbox so the
 * rest of the engine cannot tell custom from built-in.
 */
public class ExtensionSdk(
    private val clock: MillisClock = MillisClock.SYSTEM,
    private val defaultBudget: SandboxBudget = SandboxBudget(),
) {
    private class Entry(val component: CustomComponent, val budget: SandboxBudget) {
        var calls = 0L
        var failures = 0L
        var budgetViolations = 0L
        var skipped = 0L
        var totalMillis = 0L
        var consecutiveFailures = 0
        var quarantinedUntil = Long.MIN_VALUE
        var lastError: String? = null
    }

    private val entries = LinkedHashMap<String, Entry>()

    public fun register(component: CustomComponent, budget: SandboxBudget = defaultBudget): ExtensionSdk {
        require(component.name.isNotBlank()) { "custom component name must not be blank" }
        require(component.name !in entries) { "custom component '${component.name}' already registered" }
        entries[component.name] = Entry(component, budget)
        return this
    }

    public fun names(): List<String> = entries.keys.toList()

    public fun metrics(name: String): ExtensionMetrics? {
        val entry = entries[name] ?: return null
        val health = when {
            clock.nowMillis() < entry.quarantinedUntil -> ExtensionHealth.QUARANTINED
            entry.consecutiveFailures > 0 -> ExtensionHealth.DEGRADED
            else -> ExtensionHealth.HEALTHY
        }
        return ExtensionMetrics(
            name = name,
            calls = entry.calls,
            failures = entry.failures,
            budgetViolations = entry.budgetViolations,
            skippedWhileQuarantined = entry.skipped,
            totalMillis = entry.totalMillis,
            lastError = entry.lastError,
            health = health,
        )
    }

    private fun <T> guarded(name: String, block: (CustomComponent, SandboxBudget) -> T): SandboxedResult<T> {
        val entry = entries[name] ?: return SandboxedResult.Failed("unknown custom component '$name'")
        val now = clock.nowMillis()
        if (now < entry.quarantinedUntil) {
            entry.skipped++
            return SandboxedResult.Quarantined(entry.quarantinedUntil - now)
        }
        entry.calls++
        val started = clock.nowMillis()
        return try {
            val value = block(entry.component, entry.budget)
            val elapsed = clock.nowMillis() - started
            entry.totalMillis += elapsed
            if (elapsed > entry.budget.maxMillisPerCall) {
                entry.budgetViolations++
                registerFailure(entry, "exceeded time budget: ${elapsed}ms > ${entry.budget.maxMillisPerCall}ms")
                SandboxedResult.Failed("custom component '$name' exceeded its time budget")
            } else {
                entry.consecutiveFailures = 0
                SandboxedResult.Ok(value, elapsed)
            }
        } catch (error: Throwable) {
            entry.totalMillis += clock.nowMillis() - started
            registerFailure(entry, error.message ?: error::class.simpleName ?: "error")
            SandboxedResult.Failed("custom component '$name' failed: ${entry.lastError}")
        }
    }

    private fun registerFailure(entry: Entry, reason: String) {
        entry.failures++
        entry.consecutiveFailures++
        entry.lastError = reason
        if (entry.consecutiveFailures >= entry.budget.maxConsecutiveFailures) {
            entry.quarantinedUntil = clock.nowMillis() + entry.budget.quarantineMillis
            entry.consecutiveFailures = 0
        }
    }

    public fun measure(name: String, values: Map<String, PropValue>, constraints: Constraints): SandboxedResult<Size> =
        guarded(name) { component, _ ->
            val spec = specFor(component)
            constraints.constrain(component.measure(spec.resolve(values), constraints))
        }

    public fun paint(name: String, values: Map<String, PropValue>, bounds: Rect): SandboxedResult<List<DrawOp>> {
        val result = guarded(name) { component, budget ->
            val builder = DisplayListBuilder()
            component.paint(specFor(component).resolve(values), bounds, builder)
            val ops = builder.ops()
            if (ops.size > budget.maxOps) {
                throw BudgetExceeded("emitted ${ops.size} ops, budget is ${budget.maxOps}")
            }
            ops
        }
        return when (result) {
            is SandboxedResult.Failed -> {
                entries[name]?.let { it.budgetViolations += if ("ops" in result.reason) 1 else 0 }
                result
            }
            else -> result
        }
    }

    public fun semantics(
        name: String,
        values: Map<String, PropValue>,
        bounds: Rect,
        id: String,
    ): SandboxedResult<SemanticsNode> = guarded(name) { component, budget ->
        val node = component.semantics(specFor(component).resolve(values), bounds, id)
        if (node.nodeCount() > budget.maxSemanticsNodes) {
            throw BudgetExceeded(
                "emitted ${node.nodeCount()} semantics nodes, budget is ${budget.maxSemanticsNodes}",
            )
        }
        node
    }

    private class BudgetExceeded(message: String) : RuntimeException(message)

    private fun specFor(component: CustomComponent): ComponentSpec = ComponentSpec(
        name = component.name,
        props = component.props,
        role = component.role,
        measureFn = { _, _ -> Size.ZERO },
        paintFn = { _, _ -> emptyList() },
    )

    /**
     * Wraps [name] as a regular [ComponentSpec]; failures degrade to a
     * placeholder box / empty semantics instead of breaking the preview.
     */
    public fun asComponentSpec(name: String): ComponentSpec? {
        val entry = entries[name] ?: return null
        val component = entry.component
        return ComponentSpec(
            name = name,
            props = component.props,
            coverage = CoverageDecl.upTo(
                FidelityLevel.L1_LAYOUT,
                note = "custom component; coverage is the author's responsibility",
            ),
            role = component.role,
            measureFn = { props, constraints ->
                when (val result = measure(name, props.toMap(), constraints)) {
                    is SandboxedResult.Ok -> result.value
                    else -> Size(100f, 48f)
                }
            },
            paintFn = { props, bounds ->
                when (val result = paint(name, props.toMap(), bounds)) {
                    is SandboxedResult.Ok -> result.value
                    else -> placeholderOps(name, bounds)
                }
            },
            semanticsFn = { props, bounds, id ->
                when (val result = semantics(name, props.toMap(), bounds, id)) {
                    is SandboxedResult.Ok -> result.value
                    else -> SemanticsNode(id = id, role = Role.CUSTOM, label = name, bounds = bounds)
                }
            },
        )
    }

    /** All registered customs as one pack, ready for [PackRegistry]. */
    public fun asPack(id: String, version: SemVer): Pack = Pack(
        id = id,
        version = version,
        description = "user custom components (sandboxed)",
        components = names().mapNotNull { asComponentSpec(it) },
    )

    private fun placeholderOps(name: String, bounds: Rect): List<DrawOp> {
        val builder = DisplayListBuilder()
        builder.rect(
            bounds,
            dev.rotalexdev.anything.preview.engine.paint.Paint(
                dev.rotalexdev.anything.preview.engine.paint.Brush.Solid(
                    dev.rotalexdev.anything.preview.engine.paint.ArgbColor.rgb(186, 26, 26),
                ),
                dev.rotalexdev.anything.preview.engine.paint.PaintStyle.Stroke(1f),
            ),
        )
        builder.text(
            name,
            dev.rotalexdev.anything.preview.engine.paint.Point(bounds.left + 4f, bounds.top + 4f),
            dev.rotalexdev.anything.preview.engine.paint.TextStyle(fontSize = 12f),
            maxWidth = bounds.width - 8f,
        )
        return builder.ops()
    }
}
