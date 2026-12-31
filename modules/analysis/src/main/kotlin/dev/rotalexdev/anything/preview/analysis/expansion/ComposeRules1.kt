package dev.rotalexdev.anything.preview.analysis.expansion

import dev.rotalexdev.anything.preview.analysis.AnalysisFile
import dev.rotalexdev.anything.preview.analysis.Severity

/*
 * Compose state and modifiers rules. Each rule is a descriptor plus a lexical check;
 * spans point at the offending text and quick fixes are offered only when
 * the replacement is mechanical and safe.
 */

/**
 * State created in composition without remember resets on every recomposition.
 */
public class CmpMutableStateNoRememberRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "cmp-mutable-state-no-remember",
        code = "CMP_MUTABLE_STATE_NO_REMEMBER",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.COMPOSE,
        title = "mutableStateOf without remember",
        description = "State created in composition without remember resets on every recomposition.",
        rationale = "Compose defects cause unnecessary recomposition, stale state or broken semantics.",
        badExample = "var count by mutableStateOf(0)",
        goodExample = "var count by remember { mutableStateOf(0) }",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val masked = KotlinScanner.masked(file.text)
        val pattern = Regex("""mutableStateOf\s*\(""")
        for (match in pattern.findAll(masked)) {
            context.checkCancelled()
            val before = masked.substring(maxOf(0, match.range.first - 30), match.range.first)
            if ("remember" in before) continue
            if ("by " in before || "= " in before) {
                context.report(
                    descriptor,
                    file.span(match.range.first, match.range.last + 1),
                    "mutableStateOf without remember resets on recomposition",
                )
            }
        }
    }
}

/**
 * remember { } capturing a parameter never updates when the parameter changes.
 */
public class CmpRememberNoKeyRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "cmp-remember-no-key",
        code = "CMP_REMEMBER_NO_KEY",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.COMPOSE,
        title = "remember without keys for changing input",
        description = "remember { } capturing a parameter never updates when the parameter changes.",
        rationale = "Compose defects cause unnecessary recomposition, stale state or broken semantics.",
        badExample = "remember { compute(id) }",
        goodExample = "remember(id) { compute(id) }",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "remember captures id without using it as a key")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("remember\\s*\\{\\s*\\w+\\s*\\([^)]*\\bid\\b")
    }
}

/**
 * LaunchedEffect(Unit) capturing changing values will not restart when they change.
 */
public class CmpLaunchedEffectNoKeyRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "cmp-launched-effect-no-key",
        code = "CMP_LAUNCHED_EFFECT_NO_KEY",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.COMPOSE,
        title = "LaunchedEffect with constant key",
        description = "LaunchedEffect(Unit) capturing changing values will not restart when they change.",
        rationale = "Compose defects cause unnecessary recomposition, stale state or broken semantics.",
        badExample = "LaunchedEffect(Unit) { load(id) }",
        goodExample = "LaunchedEffect(id) { load(id) }",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "LaunchedEffect with constant key; verify captured values")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("LaunchedEffect\\s*\\(\\s*(Unit|true)\\s*\\)")
    }
}

/**
 * A lambda key changes identity every recomposition and restarts the effect.
 */
public class CmpLaunchedEffectKeyChangeRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "cmp-launched-effect-key-change",
        code = "CMP_LAUNCHED_EFFECT_KEY_CHANGE",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.COMPOSE,
        title = "LaunchedEffect key is a lambda",
        description = "A lambda key changes identity every recomposition and restarts the effect.",
        rationale = "Compose defects cause unnecessary recomposition, stale state or broken semantics.",
        badExample = "LaunchedEffect({ load() })",
        goodExample = "LaunchedEffect(id) { load() }",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Lambda as LaunchedEffect key restarts every recomposition")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("LaunchedEffect\\s*\\(\\s*\\{")
    }
}

/**
 * Calling non-composable side effects directly in a @Composable body runs on every recomposition.
 */
public class CmpSideEffectInCompositionRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "cmp-side-effect-in-composition",
        code = "CMP_SIDE_EFFECT_IN_COMPOSITION",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.COMPOSE,
        title = "Side effect in composition",
        description = "Calling non-composable side effects directly in a @Composable body runs on every recomposition.",
        rationale = "Compose defects cause unnecessary recomposition, stale state or broken semantics.",
        badExample = "@Composable fun Screen() { analytics.log() }",
        goodExample = "LaunchedEffect(Unit) { analytics.log() }",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val masked = KotlinScanner.masked(file.text)
        if ("@Composable" !in masked) return
        for (call in SIDE_EFFECT_CALLS) {
            context.checkCancelled()
            var index = masked.indexOf(call)
            while (index >= 0) {
                val before = masked.substring(maxOf(0, index - 60), index)
                if ("LaunchedEffect" !in before && "SideEffect" !in before) {
                    context.report(
                        descriptor,
                        file.span(index, index + call.length),
                        "Side effect $call directly in composition",
                    )
                }
                index = masked.indexOf(call, index + call.length)
            }
        }
    }

    private companion object {
        val SIDE_EFFECT_CALLS: List<String> = listOf(
            "analytics.",
            "tracker.",
            "logger.",
            "logEvent(",
            "trackScreen(",
        )
    }
}

/**
 * Constructing a ViewModel directly bypasses the ViewModelStore lifecycle.
 */
public class CmpViewmodelInCompositionRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "cmp-viewmodel-in-composition",
        code = "CMP_VIEWMODEL_IN_COMPOSITION",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.COMPOSE,
        title = "ViewModel created in composition",
        description = "Constructing a ViewModel directly bypasses the ViewModelStore lifecycle.",
        rationale = "Compose defects cause unnecessary recomposition, stale state or broken semantics.",
        badExample = "val vm = MyViewModel()",
        goodExample = "val vm: MyViewModel = viewModel()",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "ViewModel constructed directly; use viewModel()")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("=\\s*\\w+ViewModel\\s*\\(")
    }
}

/**
 * Composable owning state that callers need to control should hoist it.
 */
public class CmpStateHoistingMissingRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "cmp-state-hoisting-missing",
        code = "CMP_STATE_HOISTING_MISSING",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.COMPOSE,
        title = "State not hoisted",
        description = "Composable owning state that callers need to control should hoist it.",
        rationale = "Compose defects cause unnecessary recomposition, stale state or broken semantics.",
        badExample = "@Composable fun Field() { var text by remember... }",
        goodExample = "@Composable fun Field(value, onValueChange)",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val matches = TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)
        if (matches.size <= 6) return
        val first = matches.first()
        context.report(
            descriptor,
            first.span(file),
            "Many stateful composables; consider state hoisting (" + matches.size + " occurrences, limit 6)",
        )
    }

    private companion object {
        val PATTERN: Regex = Regex("remember\\s*\\{[^}]*mutableStateOf")
    }
}

/**
 * Modifier order matters: clickable before padding makes padding part of the touch target.
 */
public class CmpModifierOrderClickablePaddingRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "cmp-modifier-order-clickable-padding",
        code = "CMP_MODIFIER_ORDER_CLICKABLE_PADDING",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.COMPOSE,
        title = "clickable before padding",
        description = "Modifier order matters: clickable before padding makes padding part of the touch target.",
        rationale = "Compose defects cause unnecessary recomposition, stale state or broken semantics.",
        badExample = "Modifier.clickable {}.padding(16.dp)",
        goodExample = "Modifier.padding(16.dp).clickable {} (if intended)",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(
                descriptor,
                match.span(file),
                "clickable before padding enlarges touch target; verify intent",
            )
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\.clickable\\s*\\{[^}]*\\}\\s*\\.padding\\s*\\(")
    }
}

/**
 * background before clip paints square corners outside the clip shape.
 */
public class CmpModifierBackgroundClipRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "cmp-modifier-background-clip",
        code = "CMP_MODIFIER_BACKGROUND_CLIP",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.COMPOSE,
        title = "background before clip",
        description = "background before clip paints square corners outside the clip shape.",
        rationale = "Compose defects cause unnecessary recomposition, stale state or broken semantics.",
        badExample = "Modifier.background(c).clip(shape)",
        goodExample = "Modifier.clip(shape).background(c)",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "clip should come before background")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\.background\\s*\\([^)]*\\)\\s*\\.clip\\s*\\(")
    }
}

/**
 * size() before fillMaxSize() makes the size call dead.
 */
public class CmpModifierFillAfterSizeRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "cmp-modifier-fill-after-size",
        code = "CMP_MODIFIER_FILL_AFTER_SIZE",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.COMPOSE,
        title = "fillMaxSize after size",
        description = "size() before fillMaxSize() makes the size call dead.",
        rationale = "Compose defects cause unnecessary recomposition, stale state or broken semantics.",
        badExample = "Modifier.size(100.dp).fillMaxSize()",
        goodExample = "choose one sizing modifier",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "fillMax* after explicit size overrides it")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\.(size|width|height)\\s*\\([^)]*\\)\\s*\\.fillMax(Size|Width|Height)\\s*\\(")
    }
}

/**
 * Color(0xFF...) literals bypass the theme and break dark mode.
 */
public class CmpHardcodedColorRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "cmp-hardcoded-color",
        code = "CMP_HARDCODED_COLOR",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.COMPOSE,
        title = "Hardcoded Color literal",
        description = "Color(0xFF...) literals bypass the theme and break dark mode.",
        rationale = "Compose defects cause unnecessary recomposition, stale state or broken semantics.",
        badExample = "Color(0xFF00696D)",
        goodExample = "MaterialTheme.colorScheme.primary",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Hardcoded color literal; use the theme")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\bColor\\s*\\(\\s*0x[0-9A-Fa-f]+")
    }
}

/**
 * Repeated dp literals should come from a spacing scale or theme.
 */
public class CmpHardcodedDpRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "cmp-hardcoded-dp",
        code = "CMP_HARDCODED_DP",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.COMPOSE,
        title = "Many hardcoded dp values",
        description = "Repeated dp literals should come from a spacing scale or theme.",
        rationale = "Compose defects cause unnecessary recomposition, stale state or broken semantics.",
        badExample = "16.dp everywhere",
        goodExample = "Spacing.medium",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val matches = TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)
        if (matches.size <= 20) return
        val first = matches.first()
        context.report(
            descriptor,
            first.span(file),
            "Many hardcoded dp values; define a spacing scale (" + matches.size + " occurrences, limit 20)",
        )
    }

    private companion object {
        val PATTERN: Regex = Regex("\\b\\d+\\.dp\\b")
    }
}

/**
 * Text with a literal string cannot be translated; use stringResource.
 */
public class CmpHardcodedTextRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "cmp-hardcoded-text",
        code = "CMP_HARDCODED_TEXT",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.COMPOSE,
        title = "Hardcoded Text string",
        description = "Text with a literal string cannot be translated; use stringResource.",
        rationale = "Compose defects cause unnecessary recomposition, stale state or broken semantics.",
        badExample = "Text(\"Hello\")",
        goodExample = "Text(stringResource(R.string.hello))",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val pattern = Regex("""Text\s*\(\s*text\s*=\s*"""")
        val plain = Regex("""Text\s*\(\s*"""")
        for (match in pattern.findAll(file.text) + plain.findAll(file.text)) {
            context.checkCancelled()
            context.report(
                descriptor,
                file.span(match.range.first, match.range.last + 1),
                "Hardcoded text in Text(); use stringResource",
            )
        }
    }
}

/**
 * Icon contentDescription null is only correct for decorative icons; verify.
 */
public class CmpIconNoDescriptionRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "cmp-icon-no-description",
        code = "CMP_ICON_NO_DESCRIPTION",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.COMPOSE,
        title = "Icon without contentDescription",
        description = "Icon contentDescription null is only correct for decorative icons; verify.",
        rationale = "Compose defects cause unnecessary recomposition, stale state or broken semantics.",
        badExample = "Icon(Icons.Default.Share, null)",
        goodExample = "Icon(Icons.Default.Share, stringResource(R.string.share))",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Icon with null contentDescription; confirm it is decorative")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\bIcon\\s*\\([^)]*,\\s*null\\s*\\)")
    }
}

/**
 * Image contentDescription null hides meaningful images from screen readers.
 */
public class CmpImageNoDescriptionRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "cmp-image-no-description",
        code = "CMP_IMAGE_NO_DESCRIPTION",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.COMPOSE,
        title = "Image without contentDescription",
        description = "Image contentDescription null hides meaningful images from screen readers.",
        rationale = "Compose defects cause unnecessary recomposition, stale state or broken semantics.",
        badExample = "Image(painter, null)",
        goodExample = "Image(painter, stringResource(R.string.photo))",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Image with null contentDescription; confirm decorative")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\bImage\\s*\\([^)]*,\\s*null\\s*\\)")
    }
}

/**
 * clickable on non-button elements should declare a Role for accessibility.
 */
public class CmpClickableNoRoleRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "cmp-clickable-no-role",
        code = "CMP_CLICKABLE_NO_ROLE",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.COMPOSE,
        title = "clickable without role",
        description = "clickable on non-button elements should declare a Role for accessibility.",
        rationale = "Compose defects cause unnecessary recomposition, stale state or broken semantics.",
        badExample = "Modifier.clickable { } on Box",
        goodExample = "Modifier.clickable(role = Role.Button) { }",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val matches = TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)
        if (matches.size <= 8) return
        val first = matches.first()
        context.report(
            descriptor,
            first.span(file),
            "Many clickable modifiers; check Role semantics (" + matches.size + " occurrences, limit 8)",
        )
    }

    private companion object {
        val PATTERN: Regex = Regex("\\.clickable\\s*\\{")
    }
}

/**
 * Explicit size below 48dp on an interactive element is a small touch target.
 */
public class CmpTouchTargetSmallRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "cmp-touch-target-small",
        code = "CMP_TOUCH_TARGET_SMALL",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.COMPOSE,
        title = "Size below 48dp on clickable",
        description = "Explicit size below 48dp on an interactive element is a small touch target.",
        rationale = "Compose defects cause unnecessary recomposition, stale state or broken semantics.",
        badExample = "Modifier.size(32.dp).clickable {}",
        goodExample = "Modifier.size(48.dp).clickable {}",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Touch target below 48dp")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\.size\\s*\\(\\s*([0-9]|[1-3][0-9]|4[0-7])\\.dp\\s*\\)\\s*\\.clickable")
    }
}

/**
 * items() without a stable key loses item state on reorder/insert.
 */
public class CmpLazyListNoKeyRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "cmp-lazy-list-no-key",
        code = "CMP_LAZY_LIST_NO_KEY",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.COMPOSE,
        title = "Lazy list items without key",
        description = "items() without a stable key loses item state on reorder/insert.",
        rationale = "Compose defects cause unnecessary recomposition, stale state or broken semantics.",
        badExample = "items(users) { UserRow(it) }",
        goodExample = "items(users, key = { it.id }) { UserRow(it) }",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Lazy items without a stable key")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\bitems\\s*\\(\\s*\\w+\\s*\\)\\s*\\{")
    }
}

/**
 * Using the index as key defeats item identity.
 */
public class CmpLazyListIndexKeyRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "cmp-lazy-list-index-key",
        code = "CMP_LAZY_LIST_INDEX_KEY",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.COMPOSE,
        title = "Lazy list key is index",
        description = "Using the index as key defeats item identity.",
        rationale = "Compose defects cause unnecessary recomposition, stale state or broken semantics.",
        badExample = "itemsIndexed(users) { index, user -> } with key=index",
        goodExample = "key = { _, user -> user.id }",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Index as lazy item key breaks item state")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("key\\s*=\\s*\\{\\s*(index|it)\\s*->\\s*(index|it)\\s*\\}")
    }
}

/**
 * Filtering/sorting state in composition reruns every recomposition; use derivedStateOf.
 */
public class CmpDerivedStateMissingRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "cmp-derived-state-missing",
        code = "CMP_DERIVED_STATE_MISSING",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.COMPOSE,
        title = "Derived state computed in composition",
        description = "Filtering/sorting state in composition reruns every recomposition; use derivedStateOf.",
        rationale = "Compose defects cause unnecessary recomposition, stale state or broken semantics.",
        badExample = "val visible = items.filter { it.ok }",
        goodExample = "val visible by remember { derivedStateOf { items.filter { it.ok } } }",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(
                descriptor,
                match.span(file),
                "Derived collection computed in composition; consider derivedStateOf",
            )
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("val\\s+\\w+\\s*=\\s*\\w+\\.(filter|sortedBy|sorted|map)\\s*\\{")
    }
}

/**
 * collectAsState keeps collecting in background; prefer collectAsStateWithLifecycle.
 */
public class CmpCollectAsStateRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "cmp-collect-as-state",
        code = "CMP_COLLECT_AS_STATE",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.COMPOSE,
        title = "collectAsState without lifecycle",
        description = "collectAsState keeps collecting in background; prefer collectAsStateWithLifecycle.",
        rationale = "Compose defects cause unnecessary recomposition, stale state or broken semantics.",
        badExample = "flow.collectAsState()",
        goodExample = "flow.collectAsStateWithLifecycle()",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Prefer collectAsStateWithLifecycle")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\.collectAsState\\s*\\(")
    }
}

/**
 * CompositionLocal holding mutable state causes wide recomposition.
 */
public class CmpCompositionLocalMutableRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "cmp-composition-local-mutable",
        code = "CMP_COMPOSITION_LOCAL_MUTABLE",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.COMPOSE,
        title = "Mutable CompositionLocal",
        description = "CompositionLocal holding mutable state causes wide recomposition.",
        rationale = "Compose defects cause unnecessary recomposition, stale state or broken semantics.",
        badExample = "val LocalState = compositionLocalOf { mutableStateOf(0) }",
        goodExample = "staticCompositionLocalOf or hoisted state",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Mutable state in CompositionLocal")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("compositionLocalOf\\s*\\{[^}]*mutableStateOf")
    }
}

/**
 * staticCompositionLocalOf invalidates the whole subtree when the value changes.
 */
public class CmpStaticLocalForChangingRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "cmp-static-local-for-changing",
        code = "CMP_STATIC_LOCAL_FOR_CHANGING",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.COMPOSE,
        title = "staticCompositionLocalOf for changing value",
        description = "staticCompositionLocalOf invalidates the whole subtree when the value changes.",
        rationale = "Compose defects cause unnecessary recomposition, stale state or broken semantics.",
        badExample = "staticCompositionLocalOf { theme }",
        goodExample = "compositionLocalOf for changing values",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val matches = TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)
        if (matches.size <= 3) return
        val first = matches.first()
        context.report(
            descriptor,
            first.span(file),
            "staticCompositionLocalOf invalidates whole subtree on change (" + matches.size + " occurrences, limit 3)",
        )
    }

    private companion object {
        val PATTERN: Regex = Regex("staticCompositionLocalOf")
    }
}

/**
 * @Preview without showBackground renders on transparency and hides contrast issues.
 */
public class CmpPreviewNoBackgroundRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "cmp-preview-no-background",
        code = "CMP_PREVIEW_NO_BACKGROUND",
        severity = severityOverride ?: Severity.HINT,
        category = RuleCategory.COMPOSE,
        title = "Preview without background",
        description = "@Preview without showBackground renders on transparency and hides contrast issues.",
        rationale = "Compose defects cause unnecessary recomposition, stale state or broken semantics.",
        badExample = "@Preview",
        goodExample = "@Preview(showBackground = true)",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Preview without showBackground")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("@Preview\\s*\\n")
    }
}

/**
 * All Compose state and modifiers rules in this file.
 */
public fun composeRules1(): List<ExpansionRule> = listOf(
    CmpMutableStateNoRememberRule(),
    CmpRememberNoKeyRule(),
    CmpLaunchedEffectNoKeyRule(),
    CmpLaunchedEffectKeyChangeRule(),
    CmpSideEffectInCompositionRule(),
    CmpViewmodelInCompositionRule(),
    CmpStateHoistingMissingRule(),
    CmpModifierOrderClickablePaddingRule(),
    CmpModifierBackgroundClipRule(),
    CmpModifierFillAfterSizeRule(),
    CmpHardcodedColorRule(),
    CmpHardcodedDpRule(),
    CmpHardcodedTextRule(),
    CmpIconNoDescriptionRule(),
    CmpImageNoDescriptionRule(),
    CmpClickableNoRoleRule(),
    CmpTouchTargetSmallRule(),
    CmpLazyListNoKeyRule(),
    CmpLazyListIndexKeyRule(),
    CmpDerivedStateMissingRule(),
    CmpCollectAsStateRule(),
    CmpCompositionLocalMutableRule(),
    CmpStaticLocalForChangingRule(),
    CmpPreviewNoBackgroundRule(),
)
