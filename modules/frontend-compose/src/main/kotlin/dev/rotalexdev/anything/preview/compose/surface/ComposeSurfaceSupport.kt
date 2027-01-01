package dev.rotalexdev.anything.preview.compose.surface

import dev.rotalexdev.anything.preview.unified.spi.ApiDeclaration
import dev.rotalexdev.anything.preview.unified.spi.ApiDeclarationKind
import dev.rotalexdev.anything.preview.unified.spi.ApiSurface
import dev.rotalexdev.anything.preview.unified.spi.ApiSurfaceConsumer
import dev.rotalexdev.anything.preview.unified.spi.DeclarationSupport
import dev.rotalexdev.anything.preview.unified.spi.DerivedSupport
import dev.rotalexdev.anything.preview.unified.spi.RendererCapabilities
import dev.rotalexdev.anything.preview.unified.spi.SupportLevel
import dev.rotalexdev.anything.preview.unified.spi.SurfaceDerivation

/**
 * Compose consumption of the extracted API surface (Jessica 2026-12-31:
 * no hand-maintained component/modifier catalogs).
 *
 * Classification is derived from the declarations themselves:
 *  - a *component* is a public callable annotated `@Composable` whose
 *    receiver is not `Modifier`;
 *  - a *modifier* is a public callable/property whose receiver is
 *    `Modifier` (the extension-receiver fact extraction records);
 *  - a *state/animation/effect API* is a callable returning a state-like
 *    type or annotated/returning per the runtime model — still derived
 *    from return types, not from a name list. The small set of type names
 *    below is the renderer's *capability vocabulary* (types it can
 *    materialise), which is exactly what [RendererCapabilities] declares;
 *    it is not a component catalog: adding a component to the library
 *    needs no edit here.
 *
 * The interpreter dispatches through [ComposeDispatchTable], built from
 * the same derivation, so "supported" and "actually dispatchable" can
 * never drift apart the way a catalog and an evaluator do.
 * Experimental until v1.0 (8B).
 */

public enum class ComposeDeclarationRole {
    Component,
    Modifier,
    StateFactory,
    Effect,
    Animation,
    Annotation,
    Type,
    Other,
}

/** Role derived from one declaration's own facts. */
public fun ApiDeclaration.composeRole(): ComposeDeclarationRole = when {
    kind == ApiDeclarationKind.Annotation -> ComposeDeclarationRole.Annotation
    kind == ApiDeclarationKind.Type -> ComposeDeclarationRole.Type
    receiverType?.let { SurfaceDerivation.simpleTypeName(it) } == "Modifier" ->
        ComposeDeclarationRole.Modifier
    hasAnnotation("Composable") -> ComposeDeclarationRole.Component
    returnType?.let { SurfaceDerivation.simpleTypeName(it) } in STATE_RETURN_TYPES ->
        ComposeDeclarationRole.StateFactory
    parameters.any { SurfaceDerivation.isFunctionType(it.type) } &&
        returnType?.let { SurfaceDerivation.simpleTypeName(it) } == "Unit" &&
        simpleName.endsWith("Effect") -> ComposeDeclarationRole.Effect
    simpleName.startsWith("animate") || returnType?.let {
        SurfaceDerivation.simpleTypeName(it)
    } == "Animatable" -> ComposeDeclarationRole.Animation
    else -> ComposeDeclarationRole.Other
}

/** Return types that make a callable a state factory (capability vocabulary). */
private val STATE_RETURN_TYPES: Set<String> = setOf(
    "MutableState", "State", "MutableIntState", "MutableLongState",
    "MutableFloatState", "MutableDoubleState", "DerivedState",
    "SnapshotFlow", "StateFlow", "MutableStateFlow",
)

/**
 * Types this renderer can materialise from preview source. This is the
 * honest capability declaration: everything the interpreter's value model
 * plus the state/animation runtime can construct. A component taking a
 * type outside this set derives Degraded/Unsupported automatically.
 */
public val composeRendererCapabilities: RendererCapabilities = RendererCapabilities(
    materialisableTypes = setOf(
        // Kotlin basics the subset interpreter evaluates natively.
        "String", "CharSequence", "Int", "Long", "Float", "Double", "Boolean",
        "Char", "Byte", "Short", "Unit", "Any", "List", "MutableList", "Set",
        "Map", "Pair", "Triple", "IntRange", "LongRange",
        // Compose value types the preview models as values.
        "Dp", "Sp", "Color", "Modifier", "Alignment", "Arrangement",
        "FontWeight", "FontStyle", "TextAlign", "TextOverflow", "ContentScale",
        "Shape", "BorderStroke", "Brush", "ImageVector", "Painter",
        "PaddingValues", "Offset", "Size", "IntOffset", "IntSize",
        "Density", "LayoutDirection", "SemanticsPropertyReceiver",
        // State holders the faithful runtime implements.
        "MutableState", "State", "MutableIntState", "MutableLongState",
        "MutableFloatState", "MutableDoubleState", "ScrollState",
        "LazyListState", "PagerState", "TextFieldState",
        // Animation specs the seek(t) model implements.
        "AnimationSpec", "FiniteAnimationSpec", "InfiniteAnimationSpec",
        "Easing", "Animatable", "Transition",
        // Interaction/callback shapes recorded as specs.
        "MutableInteractionSource", "FocusRequester", "BringIntoViewRequester",
    ),
    executesContentLambda = true,
    holdsState = true,
    appliesModifierChain = true,
    seeksAnimation = true,
    runsEffectsOnVirtualClock = true,
    recomposesByScope = true,
)

/**
 * Derives Compose support from an extracted [ApiSurface]. Pure function of
 * (surface, capabilities): re-running it against a newer library surface
 * is the whole coverage-update procedure.
 */
public class ComposeSurfaceSupport(
    override val capabilities: RendererCapabilities = composeRendererCapabilities,
) : ApiSurfaceConsumer {

    override fun derive(surface: ApiSurface): DerivedSupport {
        val entries = surface.publicDeclarations().map { declaration ->
            deriveOne(declaration)
        }
        return DerivedSupport(surface, entries)
    }

    private fun deriveOne(declaration: ApiDeclaration): DeclarationSupport {
        val role = declaration.composeRole()
        val extraReasons = ArrayList<String>()
        when (role) {
            ComposeDeclarationRole.Component -> {
                val contentParams = declaration.parameters.filter {
                    SurfaceDerivation.isFunctionType(it.type)
                }
                if (contentParams.isNotEmpty() && !capabilities.executesContentLambda) {
                    extraReasons += "content lambda cannot be executed by this renderer"
                }
                if (declaration.parameters.any {
                        SurfaceDerivation.simpleTypeName(it.type) == "Modifier"
                    } && !capabilities.appliesModifierChain
                ) {
                    extraReasons += "modifier chain cannot be applied by this renderer"
                }
            }
            ComposeDeclarationRole.Modifier -> {
                if (!capabilities.appliesModifierChain) {
                    extraReasons += "modifier chain cannot be applied by this renderer"
                }
            }
            ComposeDeclarationRole.StateFactory -> {
                if (!capabilities.holdsState) {
                    extraReasons += "state cannot be held by this renderer"
                }
            }
            ComposeDeclarationRole.Effect -> {
                if (!capabilities.runsEffectsOnVirtualClock) {
                    extraReasons += "effects cannot run on a virtual clock in this renderer"
                }
            }
            ComposeDeclarationRole.Animation -> {
                if (!capabilities.seeksAnimation) {
                    extraReasons += "animation cannot be seeked by this renderer"
                }
            }
            else -> Unit
        }
        if (declaration.isDeprecated) {
            extraReasons += "declaration is deprecated in the extracted surface"
        }
        return when (declaration.kind) {
            ApiDeclarationKind.Callable, ApiDeclarationKind.Property ->
                SurfaceDerivation.deriveCallable(declaration, capabilities, extraReasons)
            ApiDeclarationKind.Type, ApiDeclarationKind.Annotation ->
                DeclarationSupport(
                    declaration = declaration,
                    level = if (extraReasons.isEmpty()) SupportLevel.Supported else SupportLevel.Degraded,
                    reasons = extraReasons,
                )
        }
    }
}

/** Role-grouped view of a [DerivedSupport]: components, modifiers, … */
public fun DerivedSupport.byRole(role: ComposeDeclarationRole): List<DeclarationSupport> =
    entries.filter { it.declaration.composeRole() == role }

public fun DerivedSupport.roleSummary(): String =
    ComposeDeclarationRole.entries
        .map { role -> role to byRole(role) }
        .filter { it.second.isNotEmpty() }
        .joinToString("\n") { (role, entries) ->
            val supported = entries.count { it.level == SupportLevel.Supported }
            val degraded = entries.count { it.level == SupportLevel.Degraded }
            val unsupported = entries.count { it.level == SupportLevel.Unsupported }
            "$role: $supported supported, $degraded degraded, $unsupported unsupported " +
                "of ${entries.size} extracted"
        }

/**
 * Dispatch table derived from the surface: how the interpreter resolves a
 * call in preview source to a declaration. Overloads are kept; resolution
 * prefers an exact named-argument match, then arity, then declaration
 * order — deterministic, and identical for every frontend that consumes a
 * surface this way.
 */
public class ComposeDispatchTable private constructor(
    public val support: DerivedSupport,
    private val componentsByName: Map<String, List<DeclarationSupport>>,
    private val modifiersByName: Map<String, List<DeclarationSupport>>,
    private val othersByName: Map<String, List<DeclarationSupport>>,
) {
    public fun component(name: String): List<DeclarationSupport> =
        componentsByName[name].orEmpty()

    public fun modifier(name: String): List<DeclarationSupport> =
        modifiersByName[name].orEmpty()

    public fun other(name: String): List<DeclarationSupport> =
        othersByName[name].orEmpty()

    public fun isKnownComponent(name: String): Boolean = name in componentsByName
    public fun isKnownModifier(name: String): Boolean = name in modifiersByName

    /**
     * Resolves one call site: [argumentNames] are the named arguments used
     * (null entry = positional), [hasTrailingLambda] whether a content
     * lambda was supplied. Returns the best-matching declaration support,
     * or null when the name is not in the extracted surface at all — the
     * honest "unknown" that no catalog can fake.
     */
    public fun resolveComponent(
        name: String,
        argumentNames: List<String?> = emptyList(),
        hasTrailingLambda: Boolean = false,
    ): DeclarationSupport? = resolve(component(name), argumentNames, hasTrailingLambda)

    public fun resolveModifier(
        name: String,
        argumentNames: List<String?> = emptyList(),
        hasTrailingLambda: Boolean = false,
    ): DeclarationSupport? = resolve(modifier(name), argumentNames, hasTrailingLambda)

    private fun resolve(
        candidates: List<DeclarationSupport>,
        argumentNames: List<String?>,
        hasTrailingLambda: Boolean,
    ): DeclarationSupport? {
        if (candidates.isEmpty()) return null
        if (candidates.size == 1) return candidates.single()
        val named = argumentNames.filterNotNull().toSet()
        val positional = argumentNames.count { it == null } + if (hasTrailingLambda) 1 else 0
        return candidates.maxWithOrNull(
            compareBy<DeclarationSupport> { candidate ->
                val params = candidate.declaration.parameters
                val namedMatches = params.count { it.name in named }
                val required = params.count { !it.hasDefault }
                val arityFits = if (positional + named.size in required..params.size) 1 else 0
                // Exact named matches dominate, then arity fit, then level.
                namedMatches * 100 + arityFits * 10 +
                    when (candidate.level) {
                        SupportLevel.Supported -> 2
                        SupportLevel.Degraded -> 1
                        SupportLevel.Unsupported -> 0
                    }
            }.thenBy { -candidates.indexOf(it) },
        )
    }

    public companion object {
        public fun from(
            surface: ApiSurface,
            consumer: ComposeSurfaceSupport = ComposeSurfaceSupport(),
        ): ComposeDispatchTable {
            val support = consumer.derive(surface)
            fun grouped(role: ComposeDeclarationRole): Map<String, List<DeclarationSupport>> =
                support.byRole(role).groupBy { it.declaration.simpleName }
            val others = support.entries
                .filter {
                    it.declaration.composeRole() != ComposeDeclarationRole.Component &&
                        it.declaration.composeRole() != ComposeDeclarationRole.Modifier
                }
                .groupBy { it.declaration.simpleName }
            return ComposeDispatchTable(
                support = support,
                componentsByName = grouped(ComposeDeclarationRole.Component),
                modifiersByName = grouped(ComposeDeclarationRole.Modifier),
                othersByName = others,
            )
        }
    }
}
