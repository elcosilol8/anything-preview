package dev.rotalexdev.anything.preview.compose.state

import dev.rotalexdev.anything.preview.compose.preview.PreviewDescriptor
import dev.rotalexdev.anything.preview.compose.preview.PreviewDiscovery
import dev.rotalexdev.anything.preview.compose.surface.ComposeDispatchTable
import dev.rotalexdev.anything.preview.unified.runtime.composition.Composition
import dev.rotalexdev.anything.preview.unified.runtime.composition.RecompositionReport
import dev.rotalexdev.anything.preview.unified.runtime.composition.SaveableStateRegistry
import dev.rotalexdev.anything.preview.unified.runtime.composition.VirtualClock
import dev.rotalexdev.anything.preview.unified.runtime.kotlin.KEnv
import dev.rotalexdev.anything.preview.unified.runtime.kotlin.KEvalException
import dev.rotalexdev.anything.preview.unified.runtime.kotlin.KPos
import dev.rotalexdev.anything.preview.unified.runtime.kotlin.KValue
import dev.rotalexdev.anything.preview.unified.runtime.kotlin.KotlinInterpreter
import dev.rotalexdev.anything.preview.unified.runtime.kotlin.KotlinParser
import dev.rotalexdev.anything.preview.unified.runtime.kotlin.display
import dev.rotalexdev.anything.preview.unified.runtime.kotlin.kValueOf
import dev.rotalexdev.anything.preview.unified.spi.ApiSurface
import dev.rotalexdev.anything.preview.unified.spi.CoverageLevel
import dev.rotalexdev.anything.preview.unified.spi.FrontendCapabilities
import dev.rotalexdev.anything.preview.unified.spi.FrontendId
import dev.rotalexdev.anything.preview.unified.spi.FrontendReadiness
import dev.rotalexdev.anything.preview.unified.spi.PreviewSourceKind
import dev.rotalexdev.anything.preview.unified.spi.SupportLevel

/*
 * Faithful Compose preview session (6A) over the broad Kotlin subset
 * (5B): `@Preview` discovery, per-scope recomposition, virtual-clock
 * effects, seek(t) animation, click dispatch.
 *
 * Component/modifier dispatch is derived from the extracted [ApiSurface]
 * when one is supplied (lane 5 extraction): a call resolves to a
 * declaration, its support level and parameter names come from that
 * declaration, and unknown names are honest diagnostics. Without a
 * surface the session still renders capitalised calls as generic nodes
 * but claims no support — there is no hand-maintained component catalog
 * to fall back to, by design (Jessica 2026-12-31).
 * Experimental until v1.0 (8B).
 */

/** One emitted preview node; children are resolved at snapshot time. */
public data class PreviewNode(
    public val path: String,
    public val name: String,
    public val props: Map<String, String> = emptyMap(),
    public val modifiers: List<String> = emptyList(),
    public val children: List<PreviewNode> = emptyList(),
    /** Support level derived from the surface; null when no surface. */
    public val support: SupportLevel? = null,
    public val hasClickHandler: Boolean = false,
) {
    public fun dump(indent: String = ""): String {
        val out = StringBuilder()
        out.append(indent).append(name)
        if (props.isNotEmpty()) {
            out.append(
                props.entries.joinToString(prefix = "(", postfix = ")") {
                    "${it.key}=${it.value}"
                },
            )
        }
        if (modifiers.isNotEmpty()) {
            out.append(" [").append(modifiers.joinToString(" -> ")).append(']')
        }
        support?.let { out.append(" <").append(it.name.lowercase()).append('>') }
        if (hasClickHandler) out.append(" (clickable)")
        out.append('\n')
        for (child in children) out.append(child.dump("$indent  "))
        return out.toString()
    }

    public fun findAll(name: String): List<PreviewNode> = (if (this.name == name) listOf(this) else emptyList()) +
        children.flatMap { it.findAll(name) }

    public fun texts(): List<String> = findAll("Text").mapNotNull { it.props["text"] ?: it.props["arg0"] }
}

public data class ComposeRuntimeConfig(
    public val maxSteps: Long = 1_000_000L,
    /** Unknown component/modifier is an error instead of a generic node. */
    public val strictUnknown: Boolean = false,
    /** Host inputs for entry parameters, by name. */
    public val inputs: Map<String, Any?> = emptyMap(),
)

public data class ComposeRuntimeResult(
    public val roots: List<PreviewNode>,
    public val report: RecompositionReport,
    public val diagnostics: List<String>,
    public val stepsUsed: Long,
    public val descriptor: PreviewDescriptor?,
    public val virtualTimeMs: Double,
) {
    public fun dump(): String = roots.joinToString("") { it.dump() }.trimEnd()
    public fun texts(): List<String> = roots.flatMap { it.texts() }
}

/** Modifier chain value: ordered specs, derived-checked against the surface. */
internal class ModifierChain(val specs: List<String>)

public class ComposeRuntimeSession(
    surface: ApiSurface? = null,
    public val config: ComposeRuntimeConfig = ComposeRuntimeConfig(),
    saveableRegistry: SaveableStateRegistry = SaveableStateRegistry(),
) : AutoCloseable {
    public val clock: VirtualClock = VirtualClock()
    public val composition: Composition = Composition(clock, saveableRegistry)
    public val dispatchTable: ComposeDispatchTable? =
        surface?.let { ComposeDispatchTable.from(it) }

    private var interpreter: KotlinInterpreter
    private var bindings: ComposeHostBindings
    private var globalEnv: KEnv? = null
    private var descriptor: PreviewDescriptor? = null
    private var lastReport: RecompositionReport = RecompositionReport.EMPTY

    // Node bookkeeping: one node per component scope path; each scope
    // records the child node paths it emitted, in order, per composition.
    private val nodeByPath = LinkedHashMap<String, PreviewNode>()
    private val childPathsByScope = LinkedHashMap<String, List<String>>()
    private val frameStack = ArrayDeque<MutableList<String>>()
    private val clickHandlers = LinkedHashMap<String, KValue.KLambda>()

    init {
        bindings = ComposeHostBindings(composition) { interpreter }
        interpreter = KotlinInterpreter(
            hostFunctions = bindings.hostFunctions(),
            hostValues = bindings.hostValues() + mapOf(
                "Modifier" to modifierValue(emptyList()),
            ),
            maxSteps = config.maxSteps,
        )
        interpreter.delayScheduler = { delayMs, continuation ->
            val effect = bindings.currentEffect
            if (effect != null) {
                effect.delayThen(delayMs) {
                    val previous = bindings.currentEffect
                    bindings.currentEffect = effect
                    try {
                        continuation()
                    } finally {
                        bindings.currentEffect = previous
                    }
                }
            } else {
                clock.schedule(delayMs, continuation)
            }
        }
        interpreter.memberResolver = { receiver, name, _ -> resolveMember(receiver, name) }
        interpreter.unknownCallHandler = { name, args, named, pos ->
            unknownCall(name, args, named, pos)
        }
        interpreter.callWrapper = { name, args, invoke ->
            // Capitalised user functions are components: each call is a
            // recompose scope, so state reads inside invalidate only it.
            if (name.firstOrNull()?.isUpperCase() == true) {
                var result: KValue = KValue.KUnit
                composition.childScope(name, inputs = args.map { it.display() }) {
                    result = invoke()
                }
                result
            } else {
                invoke()
            }
        }
    }

    public val diagnostics: List<String> get() = interpreter.diagnostics.toList()
    public val output: List<String> get() = interpreter.output.toList()

    /**
     * Evaluates [source]: discovers `@Preview` variants, picks
     * [previewName] (or the first), composes it. Without any `@Preview`,
     * runs top-level statements / a single function (snippet mode).
     */
    public fun evaluate(source: String, previewName: String? = null): ComposeRuntimeResult {
        val discovery = PreviewDiscovery.discover(source)
        for (diagnostic in discovery.diagnostics) {
            interpreter.diagnose("${diagnostic.functionName}: ${diagnostic.message}")
        }
        val chosen = when {
            previewName != null -> discovery.previews.firstOrNull {
                it.displayName == previewName ||
                    it.functionName == previewName ||
                    it.id == previewName
            }
            else -> discovery.previews.firstOrNull()
        }
        descriptor = chosen

        val parser = KotlinParser()
        val program = parser.parse(source)
        val env = interpreter.globalEnv()
        globalEnv = env
        for (decl in parser.pendingObjectExprs) {
            // Object expressions register through program execution below.
            interpreter.diagnose("object expression '${decl.name}' registered")
        }

        frameStack.clear()
        frameStack.addLast(ArrayList())
        lastReport = composition.compose {
            // Hoist + run top-level, then call the entry preview function.
            interpreter.executeProgram(program, env)
            if (chosen != null) {
                val entry = env.lookup(chosen.functionName)
                    ?: throw KEvalException(
                        "preview function '${chosen.functionName}' not found after evaluation",
                    )
                val args = entryArguments(chosen, program)
                interpreter.invoke(entry, args.first, args.second)
            }
        }
        frameStack.removeLast()
        childPathsByScope[composition.root.path] =
            childPathsByScope[composition.root.path].orEmpty()
        return result()
    }

    private fun entryArguments(
        chosen: PreviewDescriptor,
        program: dev.rotalexdev.anything.preview.unified.runtime.kotlin.KProgram,
    ): Pair<List<KValue>, Map<String, KValue>> {
        val function = program.functions.firstOrNull { it.name == chosen.functionName }
            ?: return emptyList<KValue>() to emptyMap()
        val named = LinkedHashMap<String, KValue>()
        for (param in function.params) {
            when {
                chosen.parameterValues.containsKey(param.name) ->
                    named[param.name] = providerValue(chosen.parameterValues[param.name])
                config.inputs.containsKey(param.name) ->
                    named[param.name] = kValueOf(config.inputs[param.name])
            }
        }
        return emptyList<KValue>() to named
    }

    private fun providerValue(value: Any?): KValue = when (value) {
        is Map<*, *> -> {
            val type = value["__type"] as? String ?: "Value"
            val fields = LinkedHashMap<String, KValue>()
            for ((key, fieldValue) in value) {
                if (key != "__type") fields[key.toString()] = providerValue(fieldValue)
            }
            KValue.KInstance(type, fields, isData = true)
        }
        else -> kValueOf(value)
    }

    /** Recomposes invalid scopes and returns the updated tree. */
    public fun recompose(): ComposeRuntimeResult {
        lastReport = composition.recompose()
        return result()
    }

    /** Advances virtual time (effects + animation frames), then recomposes. */
    public fun advanceTime(deltaMs: Double): ComposeRuntimeResult {
        clock.advanceBy(deltaMs)
        return recompose()
    }

    /** Seeks virtual time to [timeMs] (animation replay), then recomposes. */
    public fun seekTo(timeMs: Double): ComposeRuntimeResult {
        clock.seekTo(timeMs)
        return recompose()
    }

    /** Runs pending virtual-clock work until idle, then recomposes. */
    public fun runUntilIdle(maxVirtualMs: Double = 60_000.0): ComposeRuntimeResult {
        clock.runUntilIdle(maxVirtualMs)
        return recompose()
    }

    /** Click paths available in the current tree. */
    public fun clickPaths(): List<String> = clickHandlers.keys.toList()

    /**
     * Dispatches the click handler captured at [path] (or the first
     * handler whose node name matches), then recomposes only the scopes
     * the handler's state writes invalidated.
     */
    public fun dispatchClick(path: String): ComposeRuntimeResult {
        val handler = clickHandlers[path]
            ?: clickHandlers.entries.firstOrNull { (key, _) ->
                nodeByPath[key]?.name == path
            }?.value
            ?: throw KEvalException("no click handler at '$path' (have: ${clickHandlers.keys})")
        interpreter.invoke(handler, emptyList())
        return recompose()
    }

    /** Evaluates a host snippet against the session globals (state writes). */
    public fun dispatchSnippet(source: String): ComposeRuntimeResult {
        val env = globalEnv ?: interpreter.globalEnv().also { globalEnv = it }
        interpreter.evaluate(source, env)
        return recompose()
    }

    private fun result(): ComposeRuntimeResult = ComposeRuntimeResult(
        roots = snapshotRoots(),
        report = lastReport,
        diagnostics = diagnostics,
        stepsUsed = interpreter.stepsUsed,
        descriptor = descriptor,
        virtualTimeMs = clock.nowMs,
    )

    private fun snapshotRoots(): List<PreviewNode> {
        // Topmost emitted nodes: their parent scope emitted no node itself
        // (entry/user component scopes are transparent in the tree).
        val childPaths = childPathsByScope.values.flatten().toSet()
        return nodeByPath.keys
            .filter { it !in childPaths }
            .mapNotNull { snapshotNode(it) }
    }

    private fun snapshotNode(path: String): PreviewNode? {
        val node = nodeByPath[path] ?: return null
        val children = childPathsByScope[path].orEmpty().mapNotNull { snapshotNode(it) }
        return node.copy(children = children)
    }

    // -- component / modifier dispatch (surface-derived) --------------------

    private fun unknownCall(name: String, args: List<KValue>, named: Map<String, KValue>, pos: KPos): KValue? {
        if (name.firstOrNull()?.isUpperCase() != true) return null
        val table = dispatchTable
        val support = table?.resolveComponent(
            name,
            argumentNames = named.keys.map { it } + args.map { null },
            hasTrailingLambda = args.lastOrNull() is KValue.KLambda,
        )
        when {
            table != null && support == null -> {
                val message = "component '$name' is not in the extracted API surface " +
                    "(${table.support.surface.libraryId}); generic node emitted"
                if (config.strictUnknown) throw KEvalException(message, pos.line, pos.column)
                interpreter.diagnose(message)
            }
            support != null && support.level == SupportLevel.Unsupported -> {
                interpreter.diagnose(
                    "component '$name' is unsupported per extracted surface: " +
                        support.reasons.joinToString("; "),
                )
            }
            support != null && support.level == SupportLevel.Degraded -> {
                interpreter.diagnose(
                    "component '$name' is degraded per extracted surface: " +
                        support.reasons.joinToString("; "),
                )
            }
        }
        emitComponent(name, args, named, support?.level, support?.declaration?.parameters?.map { it.name })
        return KValue.KUnit
    }

    private fun emitComponent(
        name: String,
        args: List<KValue>,
        named: Map<String, KValue>,
        support: SupportLevel?,
        parameterNames: List<String>?,
    ) {
        val contentLambda = (args.lastOrNull() as? KValue.KLambda)
            ?: named["content"] as? KValue.KLambda
            ?: named.values.filterIsInstance<KValue.KLambda>().lastOrNull()
                ?.takeIf { named.keys.lastOrNull() in setOf("content", "body") }
        val props = LinkedHashMap<String, String>()
        var modifiers: List<String> = emptyList()
        var clickHandler: KValue.KLambda? = null

        val positional = if (contentLambda != null && args.lastOrNull() === contentLambda) {
            args.dropLast(1)
        } else {
            args
        }
        for ((index, arg) in positional.withIndex()) {
            val paramName = parameterNames?.getOrNull(index) ?: "arg$index"
            when {
                arg is KValue.KHostObject && arg.payload is ModifierChain ->
                    modifiers = (arg.payload as ModifierChain).specs
                arg is KValue.KLambda -> clickHandler = arg
                else -> props[paramName] = formatProp(arg)
            }
        }
        for ((paramName, arg) in named) {
            when {
                arg is KValue.KHostObject && arg.payload is ModifierChain ->
                    modifiers = (arg.payload as ModifierChain).specs
                paramName == "onClick" && arg is KValue.KLambda -> clickHandler = arg
                arg is KValue.KLambda && paramName in setOf("content", "body") -> Unit
                arg is KValue.KLambda -> props[paramName] = "<lambda>"
                else -> props[paramName] = formatProp(arg)
            }
        }

        val scope = composition.childScope(name, inputs = props.values.toList() + modifiers) {
            val scopePath = composition.currentScope.path
            val frame = ArrayList<String>()
            frameStack.addLast(frame)
            if (contentLambda != null) {
                interpreter.invoke(contentLambda, emptyList())
            }
            frameStack.removeLast()
            childPathsByScope[scopePath] = frame.toList()
            if (clickHandler != null) {
                clickHandlers[scopePath] = clickHandler
            }
            nodeByPath[scopePath] = PreviewNode(
                path = scopePath,
                name = name,
                props = props.toMap(),
                modifiers = modifiers,
                support = support,
                hasClickHandler = clickHandler != null,
            )
        }
        val nodePath = scope.path
        frameStack.lastOrNull()?.add(nodePath)
        // Root frame bookkeeping for snapshotRoots.
        val parentPath = composition.currentScope.path
        if (parentPath == composition.root.path) {
            val existing = childPathsByScope[parentPath].orEmpty()
            if (nodePath !in existing) {
                childPathsByScope[parentPath] = existing + nodePath
            }
        }
    }

    private fun formatProp(value: KValue): String = when {
        value is KValue.KHostObject && value.hostType == "Dp" -> "${value.payload}.dp"
        value is KValue.KHostObject && value.hostType == "Sp" -> "${value.payload}.sp"
        value is KValue.KHostObject && value.hostType.startsWith("Constant:") ->
            value.payload as? String ?: value.display()
        value is KValue.KHostObject && value.payload is ModifierChain ->
            (value.payload as ModifierChain).specs.joinToString(" -> ")
        else -> value.display()
    }

    private fun modifierValue(specs: List<String>): KValue = KValue.KHostObject("Modifier", ModifierChain(specs))

    private fun resolveMember(receiver: KValue, name: String): KValue? {
        // Dimension extensions: 16.dp / 14.sp / 0.5f.alpha handled as values.
        if (name == "dp" || name == "sp") {
            val numeric = when (receiver) {
                is KValue.KInt -> receiver.value.toDouble()
                is KValue.KDouble -> receiver.value
                else -> null
            }
            if (numeric != null) {
                return KValue.KHostObject(
                    if (name == "dp") "Dp" else "Sp",
                    numeric,
                    mapOf(
                        "value" to KValue.KDouble(numeric),
                    ),
                )
            }
        }
        if (receiver is KValue.KHostObject && receiver.payload is ModifierChain) {
            val chain = receiver.payload as ModifierChain
            val table = dispatchTable
            val support = table?.resolveModifier(name)
            if (table != null && support == null) {
                val message = "modifier '$name' is not in the extracted API surface " +
                    "(${table.support.surface.libraryId}); recorded as generic spec"
                if (config.strictUnknown) throw KEvalException(message)
                interpreter.diagnose(message)
            } else if (support != null && support.level != SupportLevel.Supported) {
                interpreter.diagnose(
                    "modifier '$name' is ${support.level.name.lowercase()} per extracted " +
                        "surface: ${support.reasons.joinToString("; ")}",
                )
            }
            return KValue.KHostFunction(name) { _, args, named ->
                val argText = (
                    args.map { formatProp(it) } +
                        named.entries.map { "${it.key}=${formatProp(it.value)}" }
                    )
                    .joinToString(", ")
                val spec = if (argText.isEmpty()) name else "$name($argText)"
                modifierValue(chain.specs + spec)
            }
        }
        // Modifier chain starting from a spec value: Modifier is the root
        // host value; chained calls arrive here through the chain payload.
        return null
    }

    override fun close() {
        bindings.close()
        composition.close()
    }

    public companion object {
        /** Readiness declaration for this frontend (3B contract). */
        public val readiness: FrontendReadiness = FrontendReadiness(
            frontendId = FrontendId("compose"),
            displayName = "Compose (Kotlin source)",
            sourceKinds = setOf(PreviewSourceKind.ComposeKotlin),
            capabilities = FrontendCapabilities(
                entrypointDiscovery = true,
                derivesSupportFromSurface = true,
                statefulSession = true,
                scopedRecomposition = true,
                virtualClockEffects = true,
                seekableAnimation = true,
                actionDispatch = true,
                surfaceCoverage = true,
            ),
            surfaceLibraryId = "androidx.compose",
            coverageLevel = CoverageLevel.L0,
        )
    }
}
