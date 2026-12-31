package dev.rotalexdev.anything.preview.analysis.expansion

import dev.rotalexdev.anything.preview.analysis.AnalysisFile
import dev.rotalexdev.anything.preview.analysis.Severity

/*
 * Compose API usage rules. Each rule is a descriptor plus a lexical check;
 * spans point at the offending text and quick fixes are offered only when
 * the replacement is mechanical and safe.
 */

/**
 * Preview functions should be private; they are not production API.
 */
public class CmpPreviewPublicRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "cmp-preview-public",
        code = "CMP_PREVIEW_PUBLIC",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.COMPOSE,
        title = "Public preview composable",
        description = "Preview functions should be private; they are not production API.",
        rationale = "Compose defects cause unnecessary recomposition, stale state or broken semantics.",
        badExample = "@Preview @Composable fun FooPreview()",
        goodExample = "private fun FooPreview()",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val masked = KotlinScanner.masked(file.text)
        val pattern = Regex("""@Preview[^)]*\)?\s*@Composable\s+(private\s+)?fun\s+(\w+)""")
        for (match in pattern.findAll(masked)) {
            context.checkCancelled()
            if (match.groupValues[1].isEmpty()) {
                context.report(
                    descriptor,
                    file.span(match.range.first, match.range.last + 1),
                    "Preview ${match.groupValues[2]} should be private",
                )
            }
        }
    }
}

/**
 * @Composable functions should return Unit; returning values breaks restartability assumptions.
 */
public class CmpComposableReturnsValueRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "cmp-composable-returns-value",
        code = "CMP_COMPOSABLE_RETURNS_VALUE",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.COMPOSE,
        title = "Composable returns a value",
        description = "@Composable functions should return Unit; returning values breaks restartability assumptions.",
        rationale = "Compose defects cause unnecessary recomposition, stale state or broken semantics.",
        badExample = "@Composable fun Foo(): Int",
        goodExample = "return via state or callback",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Composable should return Unit")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("@Composable\\s+(private\\s+)?fun\\s+\\w+\\s*\\([^)]*\\)\\s*:\\s*[A-Z]")
    }
}

/**
 * @Composable functions returning Unit are named like types: PascalCase.
 */
public class CmpComposableNameNotPascalRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "cmp-composable-name-not-pascal",
        code = "CMP_COMPOSABLE_NAME_NOT_PASCAL",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.COMPOSE,
        title = "Composable name not PascalCase",
        description = "@Composable functions returning Unit are named like types: PascalCase.",
        rationale = "Compose defects cause unnecessary recomposition, stale state or broken semantics.",
        badExample = "@Composable fun myScreen()",
        goodExample = "@Composable fun MyScreen()",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Composable " + match.group(2) + " should be PascalCase")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("@Composable\\s+(private\\s+)?fun\\s+([a-z]\\w*)\\s*\\(")
    }
}

/**
 * Public composables should accept a Modifier with a default for caller layout control.
 */
public class CmpModifierParamMissingRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "cmp-modifier-param-missing",
        code = "CMP_MODIFIER_PARAM_MISSING",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.COMPOSE,
        title = "Composable without Modifier parameter",
        description = "Public composables should accept a Modifier with a default for caller layout control.",
        rationale = "Compose defects cause unnecessary recomposition, stale state or broken semantics.",
        badExample = "@Composable fun Card(title: String)",
        goodExample = "@Composable fun Card(title: String, modifier: Modifier = Modifier)",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val masked = KotlinScanner.masked(file.text)
        val pattern = Regex("""@Composable\s+(private\s+)?fun\s+(\w+)\s*\(([^)]*)\)""")
        for (match in pattern.findAll(masked)) {
            context.checkCancelled()
            if (match.groupValues[1].isNotEmpty()) continue
            val params = match.groupValues[3]
            if (params.isBlank()) continue
            if ("Modifier" !in params) {
                context.report(
                    descriptor,
                    file.span(match.range.first, match.range.last + 1),
                    "Composable ${match.groupValues[2]} has no Modifier parameter",
                )
            }
        }
    }
}

/**
 * Modifier should be the first optional parameter by convention.
 */
public class CmpModifierParamNotFirstOptionalRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "cmp-modifier-param-not-first-optional",
        code = "CMP_MODIFIER_PARAM_NOT_FIRST_OPTIONAL",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.COMPOSE,
        title = "Modifier not first optional parameter",
        description = "Modifier should be the first optional parameter by convention.",
        rationale = "Compose defects cause unnecessary recomposition, stale state or broken semantics.",
        badExample = "fun Card(title: String, count: Int = 0, modifier: Modifier = Modifier)",
        goodExample = "fun Card(title: String, modifier: Modifier = Modifier, count: Int = 0)",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Modifier should be the first optional parameter")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("fun\\s+\\w+\\s*\\([^)]*=\\s*[^,)]+,\\s*modifier\\s*:\\s*Modifier")
    }
}

/**
 * List/Set/Map parameters are unstable and skip recomposition checks; use ImmutableList or @Immutable.
 */
public class CmpUnstableCollectionParamRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "cmp-unstable-collection-param",
        code = "CMP_UNSTABLE_COLLECTION_PARAM",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.COMPOSE,
        title = "Unstable collection parameter",
        description = "List/Set/Map parameters are unstable and skip recomposition checks; " +
            "use ImmutableList or @Immutable.",
        rationale = "Compose defects cause unnecessary recomposition, stale state or broken semantics.",
        badExample = "@Composable fun List(items: List<Item>)",
        goodExample = "items: ImmutableList<Item>",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Unstable collection parameter; consider ImmutableList")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("@Composable\\s+fun\\s+\\w+\\s*\\([^)]*:\\s*(List|Set|Map)<")
    }
}

/**
 * Lambda parameters recreated each recomposition break skipping; remember them at call sites.
 */
public class CmpLambdaParamUnstableRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "cmp-lambda-param-unstable",
        code = "CMP_LAMBDA_PARAM_UNSTABLE",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.COMPOSE,
        title = "Lambda parameter captures",
        description = "Lambda parameters recreated each recomposition break skipping; remember them at call sites.",
        rationale = "Compose defects cause unnecessary recomposition, stale state or broken semantics.",
        badExample = "onClick = { vm.open(id) } inline everywhere",
        goodExample = "remember(id) { { vm.open(id) } }",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val matches = TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)
        if (matches.size <= 12) return
        val first = matches.first()
        context.report(
            descriptor,
            first.span(file),
            "Many inline onClick lambdas; check stability (" + matches.size + " occurrences, limit 12)",
        )
    }

    private companion object {
        val PATTERN: Regex = Regex("onClick\\s*=\\s*\\{")
    }
}

/**
 * rememberCoroutineScope for one-shot init work belongs in LaunchedEffect.
 */
public class CmpRememberCoroutineScopeMisuseRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "cmp-remember-coroutine-scope-misuse",
        code = "CMP_REMEMBER_COROUTINE_SCOPE_MISUSE",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.COMPOSE,
        title = "rememberCoroutineScope for init work",
        description = "rememberCoroutineScope for one-shot init work belongs in LaunchedEffect.",
        rationale = "Compose defects cause unnecessary recomposition, stale state or broken semantics.",
        badExample = "scope.launch { load() } in body",
        goodExample = "LaunchedEffect(Unit) { load() }",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "rememberCoroutineScope is for event handlers, not init work")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("rememberCoroutineScope\\s*\\(\\s*\\)")
    }
}

/**
 * DisposableEffect must clean up in onDispose or it leaks listeners.
 */
public class CmpDisposableEffectNoDisposeRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "cmp-disposable-effect-no-dispose",
        code = "CMP_DISPOSABLE_EFFECT_NO_DISPOSE",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.COMPOSE,
        title = "DisposableEffect without onDispose",
        description = "DisposableEffect must clean up in onDispose or it leaks listeners.",
        rationale = "Compose defects cause unnecessary recomposition, stale state or broken semantics.",
        badExample = "DisposableEffect(key) { register() }",
        goodExample = "DisposableEffect(key) { register(); onDispose { unregister() } }",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val masked = KotlinScanner.masked(file.text)
        val pattern = Regex("""DisposableEffect\s*\(""")
        for (match in pattern.findAll(masked)) {
            context.checkCancelled()
            val window = masked.substring(
                match.range.first,
                minOf(masked.length, match.range.first + 600),
            )
            if ("onDispose" !in window) {
                context.report(
                    descriptor,
                    file.span(match.range.first, match.range.last + 1),
                    "DisposableEffect without onDispose cleanup",
                )
            }
        }
    }
}

/**
 * SideEffect runs after every successful recomposition; verify it is idempotent.
 */
public class CmpSideEffectBlockRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "cmp-side-effect-block",
        code = "CMP_SIDE_EFFECT_BLOCK",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.COMPOSE,
        title = "SideEffect block",
        description = "SideEffect runs after every successful recomposition; verify it is idempotent.",
        rationale = "Compose defects cause unnecessary recomposition, stale state or broken semantics.",
        badExample = "SideEffect { publish(state) }",
        goodExample = "LaunchedEffect(state) { publish(state) }",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val matches = TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)
        if (matches.size <= 2) return
        val first = matches.first()
        context.report(
            descriptor,
            first.span(file),
            "SideEffect runs on every recomposition (" + matches.size + " occurrences, limit 2)",
        )
    }

    private companion object {
        val PATTERN: Regex = Regex("\\bSideEffect\\s*\\{")
    }
}

/**
 * produceState with constant keys will not restart for new inputs.
 */
public class CmpProduceStateNoKeyRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "cmp-produce-state-no-key",
        code = "CMP_PRODUCE_STATE_NO_KEY",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.COMPOSE,
        title = "produceState without keys",
        description = "produceState with constant keys will not restart for new inputs.",
        rationale = "Compose defects cause unnecessary recomposition, stale state or broken semantics.",
        badExample = "produceState(initial) { load(id) }",
        goodExample = "produceState(initial, id) { load(id) }",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "produceState without keys for its inputs")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("produceState\\s*\\(\\s*[^,)]+\\)\\s*\\{")
    }
}

/**
 * snapshotFlow is powerful but easy to over-trigger; verify distinctUntilChanged.
 */
public class CmpSnapshotFlowRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "cmp-snapshot-flow",
        code = "CMP_SNAPSHOT_FLOW",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.COMPOSE,
        title = "snapshotFlow usage",
        description = "snapshotFlow is powerful but easy to over-trigger; verify distinctUntilChanged.",
        rationale = "Compose defects cause unnecessary recomposition, stale state or broken semantics.",
        badExample = "snapshotFlow { state }",
        goodExample = "snapshotFlow { state }.distinctUntilChanged()",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val matches = TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)
        if (matches.size <= 2) return
        val first = matches.first()
        context.report(
            descriptor,
            first.span(file),
            "snapshotFlow may emit on every snapshot change (" + matches.size + " occurrences, limit 2)",
        )
    }

    private companion object {
        val PATTERN: Regex = Regex("\\bsnapshotFlow\\s*\\{")
    }
}

/**
 * Animation labels make tooling and debugging readable.
 */
public class CmpAnimateAsStateLabelRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "cmp-animate-as-state-label",
        code = "CMP_ANIMATE_AS_STATE_LABEL",
        severity = severityOverride ?: Severity.HINT,
        category = RuleCategory.COMPOSE,
        title = "animate*AsState without label",
        description = "Animation labels make tooling and debugging readable.",
        rationale = "Compose defects cause unnecessary recomposition, stale state or broken semantics.",
        badExample = "animateFloatAsState(target)",
        goodExample = "animateFloatAsState(target, label = \"alpha\")",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "animate*AsState without a label")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("animate\\w+AsState\\s*\\((?![^)]*label\\s*=)")
    }
}

/**
 * Infinite animations drain battery when off-screen; gate them on visibility.
 */
public class CmpInfiniteTransitionRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "cmp-infinite-transition",
        code = "CMP_INFINITE_TRANSITION",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.COMPOSE,
        title = "Infinite transition",
        description = "Infinite animations drain battery when off-screen; gate them on visibility.",
        rationale = "Compose defects cause unnecessary recomposition, stale state or broken semantics.",
        badExample = "rememberInfiniteTransition()",
        goodExample = "start/stop with lifecycle",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Infinite transition runs even off-screen")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("rememberInfiniteTransition\\s*\\(")
    }
}

/**
 * Modifier.alpha is cheaper and clearer than graphicsLayer alpha for simple fades.
 */
public class CmpGraphicsLayerAlphaRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "cmp-graphics-layer-alpha",
        code = "CMP_GRAPHICS_LAYER_ALPHA",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.COMPOSE,
        title = "alpha via graphicsLayer",
        description = "Modifier.alpha is cheaper and clearer than graphicsLayer alpha for simple fades.",
        rationale = "Compose defects cause unnecessary recomposition, stale state or broken semantics.",
        badExample = "Modifier.graphicsLayer(alpha = 0.5f)",
        goodExample = "Modifier.alpha(0.5f)",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Use Modifier.alpha for simple alpha")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("graphicsLayer\\s*\\([^)]*alpha\\s*=")
    }
}

/**
 * Allocating Paint/Path in drawBehind/drawWithContent runs every frame.
 */
public class CmpDrawBehindAllocationRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "cmp-draw-behind-allocation",
        code = "CMP_DRAW_BEHIND_ALLOCATION",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.COMPOSE,
        title = "Allocation in draw phase",
        description = "Allocating Paint/Path in drawBehind/drawWithContent runs every frame.",
        rationale = "Compose defects cause unnecessary recomposition, stale state or broken semantics.",
        badExample = "drawBehind { val paint = Paint() }",
        goodExample = "remember the Paint",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Allocation inside draw phase")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("draw(Behind|WithContent)\\s*\\{[^}]*\\b(Paint|Path)\\s*\\(")
    }
}

/**
 * Reading state in Modifier.layout causes relayout on every change; prefer offset lambda.
 */
public class CmpLayoutPhaseReadRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "cmp-layout-phase-read",
        code = "CMP_LAYOUT_PHASE_READ",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.COMPOSE,
        title = "State read in layout phase",
        description = "Reading state in Modifier.layout causes relayout on every change; prefer offset lambda.",
        rationale = "Compose defects cause unnecessary recomposition, stale state or broken semantics.",
        badExample = "Modifier.offset(x = state.dp)",
        goodExample = "Modifier.offset { IntOffset(state, 0) }",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "offset with state value relayouts; use the lambda overload")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\.offset\\s*\\(\\s*x\\s*=\\s*\\w+\\.dp")
    }
}

/**
 * SubcomposeLayout is expensive; verify a measure policy cannot do it.
 */
public class CmpSubcomposeLayoutRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "cmp-subcompose-layout",
        code = "CMP_SUBCOMPOSE_LAYOUT",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.COMPOSE,
        title = "SubcomposeLayout used",
        description = "SubcomposeLayout is expensive; verify a measure policy cannot do it.",
        rationale = "Compose defects cause unnecessary recomposition, stale state or broken semantics.",
        badExample = "SubcomposeLayout { }",
        goodExample = "Layout with custom MeasurePolicy",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "SubcomposeLayout is expensive; verify necessity")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\bSubcomposeLayout\\s*\\{")
    }
}

/**
 * BoxWithConstraints subcomposes; prefer WindowSizeClass or layout modifiers.
 */
public class CmpBoxWithConstraintsRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "cmp-box-with-constraints",
        code = "CMP_BOX_WITH_CONSTRAINTS",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.COMPOSE,
        title = "BoxWithConstraints used",
        description = "BoxWithConstraints subcomposes; prefer WindowSizeClass or layout modifiers.",
        rationale = "Compose defects cause unnecessary recomposition, stale state or broken semantics.",
        badExample = "BoxWithConstraints { }",
        goodExample = "WindowSizeClass or onSizeChanged",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "BoxWithConstraints subcomposes its content")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\bBoxWithConstraints\\s*\\{")
    }
}

/**
 * Intrinsic min/max measurements double-measure children.
 */
public class CmpIntrinsicMeasureRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "cmp-intrinsic-measure",
        code = "CMP_INTRINSIC_MEASURE",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.COMPOSE,
        title = "Intrinsic measurements",
        description = "Intrinsic min/max measurements double-measure children.",
        rationale = "Compose defects cause unnecessary recomposition, stale state or broken semantics.",
        badExample = "Modifier.width(IntrinsicSize.Max)",
        goodExample = "fixed or constrained sizing",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Intrinsic measurement double-measures")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("IntrinsicSize\\.(Min|Max)")
    }
}

/**
 * Material 2 (androidx.compose.material) mixed with Material 3 causes theme mismatches.
 */
public class CmpMaterial2ImportRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "cmp-material2-import",
        code = "CMP_MATERIAL2_IMPORT",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.COMPOSE,
        title = "Material 2 import",
        description = "Material 2 (androidx.compose.material) mixed with Material 3 causes theme mismatches.",
        rationale = "Compose defects cause unnecessary recomposition, stale state or broken semantics.",
        badExample = "import androidx.compose.material.Button",
        goodExample = "import androidx.compose.material3.Button",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Material 2 import; migrate to material3")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("import\\s+androidx\\.compose\\.material\\.(?!3)")
    }
}

/**
 * BasicTextField without decorationBox has no label/hint affordance.
 */
public class CmpFoundationTextFieldRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "cmp-foundation-text-field",
        code = "CMP_FOUNDATION_TEXT_FIELD",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.COMPOSE,
        title = "BasicTextField without decoration",
        description = "BasicTextField without decorationBox has no label/hint affordance.",
        rationale = "Compose defects cause unnecessary recomposition, stale state or broken semantics.",
        badExample = "BasicTextField(value, onValueChange)",
        goodExample = "TextField or decorationBox",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "BasicTextField needs decoration for label/hint")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\bBasicTextField\\s*\\(")
    }
}

/**
 * Scaffold content lambda padding must be applied or content hides under bars.
 */
public class CmpScaffoldPaddingIgnoredRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "cmp-scaffold-padding-ignored",
        code = "CMP_SCAFFOLD_PADDING_IGNORED",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.COMPOSE,
        title = "Scaffold padding ignored",
        description = "Scaffold content lambda padding must be applied or content hides under bars.",
        rationale = "Compose defects cause unnecessary recomposition, stale state or broken semantics.",
        badExample = "Scaffold { Content() }",
        goodExample = "Scaffold { padding -> Content(Modifier.padding(padding)) }",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Scaffold padding parameter ignored")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("Scaffold\\s*\\([^)]*\\)\\s*\\{\\s*\\w+\\s*\\(")
    }
}

/**
 * Building a nav graph inside composition recreates it; hoist or remember.
 */
public class CmpNavigationGraphBuilderRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "cmp-navigation-graph-builder",
        code = "CMP_NAVIGATION_GRAPH_BUILDER",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.COMPOSE,
        title = "Navigation graph in composition",
        description = "Building a nav graph inside composition recreates it; hoist or remember.",
        rationale = "Compose defects cause unnecessary recomposition, stale state or broken semantics.",
        badExample = "NavHost(navController, start) { } in body",
        goodExample = "remember the graph or use navigation-compose DSL once",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val matches = TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)
        if (matches.size <= 2) return
        val first = matches.first()
        context.report(
            descriptor,
            first.span(file),
            "Multiple NavHost declarations; verify graph ownership (" + matches.size + " occurrences, limit 2)",
        )
    }

    private companion object {
        val PATTERN: Regex = Regex("\\bNavHost\\s*\\(")
    }
}

/**
 * Dialog without DialogProperties cannot control dismiss behavior explicitly.
 */
public class CmpDialogNoPropertiesRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "cmp-dialog-no-properties",
        code = "CMP_DIALOG_NO_PROPERTIES",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.COMPOSE,
        title = "Dialog without properties",
        description = "Dialog without DialogProperties cannot control dismiss behavior explicitly.",
        rationale = "Compose defects cause unnecessary recomposition, stale state or broken semantics.",
        badExample = "Dialog(onDismiss) { }",
        goodExample = "Dialog(onDismiss, DialogProperties(...)) { }",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Dialog without explicit properties")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\bDialog\\s*\\(\\s*onDismiss\\w*\\s*\\)\\s*\\{")
    }
}

/**
 * All Compose API usage rules in this file.
 */
public fun composeRules2(): List<ExpansionRule> = listOf(
    CmpPreviewPublicRule(),
    CmpComposableReturnsValueRule(),
    CmpComposableNameNotPascalRule(),
    CmpModifierParamMissingRule(),
    CmpModifierParamNotFirstOptionalRule(),
    CmpUnstableCollectionParamRule(),
    CmpLambdaParamUnstableRule(),
    CmpRememberCoroutineScopeMisuseRule(),
    CmpDisposableEffectNoDisposeRule(),
    CmpSideEffectBlockRule(),
    CmpProduceStateNoKeyRule(),
    CmpSnapshotFlowRule(),
    CmpAnimateAsStateLabelRule(),
    CmpInfiniteTransitionRule(),
    CmpGraphicsLayerAlphaRule(),
    CmpDrawBehindAllocationRule(),
    CmpLayoutPhaseReadRule(),
    CmpSubcomposeLayoutRule(),
    CmpBoxWithConstraintsRule(),
    CmpIntrinsicMeasureRule(),
    CmpMaterial2ImportRule(),
    CmpFoundationTextFieldRule(),
    CmpScaffoldPaddingIgnoredRule(),
    CmpNavigationGraphBuilderRule(),
    CmpDialogNoPropertiesRule(),
)
