package dev.rotalexdev.anything.preview.analysis.expansion

import dev.rotalexdev.anything.preview.analysis.AnalysisFile
import dev.rotalexdev.anything.preview.analysis.Severity

/*
 * Compose accessibility rules. Each rule is a descriptor plus a lexical check;
 * spans point at the offending text and quick fixes are offered only when
 * the replacement is mechanical and safe.
 */

/**
 * Icons need contentDescription or explicit null for decorative.
 */
public class ComposeA11yIconNoDescRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "compose-a11y-icon-no-desc",
        code = "COMPOSE_A11Y_ICON_NO_DESC",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.ACCESSIBILITY,
        title = "Icon without contentDescription",
        description = "Icons need contentDescription or explicit null for decorative.",
        rationale = "Accessibility defects exclude users who rely on screen readers, switch access or large text.",
        badExample = "Icon(Icons.Filled.Add, null) in button",
        goodExample = "contentDescription = \"Add\"",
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
            "Icons with null contentDescription; verify decorative (" + matches.size + " occurrences, limit 3)",
        )
    }

    private companion object {
        val PATTERN: Regex = Regex("Icon\\s*\\([^,]+,\\s*null\\s*\\)")
    }
}

/**
 * clickable should declare Role.Button for accessibility services.
 */
public class ComposeA11yClickableNoRoleRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "compose-a11y-clickable-no-role",
        code = "COMPOSE_A11Y_CLICKABLE_NO_ROLE",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.ACCESSIBILITY,
        title = "clickable without role",
        description = "clickable should declare Role.Button for accessibility services.",
        rationale = "Accessibility defects exclude users who rely on screen readers, switch access or large text.",
        badExample = "Modifier.clickable {}",
        goodExample = "clickable(role = Role.Button) {}",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "clickable without role")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\.clickable\\s*\\{")
    }
}

/**
 * Composite rows should merge semantics into one node.
 */
public class ComposeA11ySemanticsMergeRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "compose-a11y-semantics-merge",
        code = "COMPOSE_A11Y_SEMANTICS_MERGE",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.ACCESSIBILITY,
        title = "Missing mergeDescendants",
        description = "Composite rows should merge semantics into one node.",
        rationale = "Accessibility defects exclude users who rely on screen readers, switch access or large text.",
        badExample = "Row { Icon; Text } clickable",
        goodExample = "semantics(mergeDescendants = true)",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val masked = KotlinScanner.masked(file.text)
        if ("clickable" in masked &&
            "mergeDescendants" !in masked &&
            "Row(" in masked
        ) {
            context.reportAt(
                descriptor,
                "clickable",
                "Clickable row without mergeDescendants semantics",
            )
        }
    }
}

/**
 * Touch targets below 48dp are hard to hit.
 */
public class ComposeA11yTouchTargetRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "compose-a11y-touch-target",
        code = "COMPOSE_A11Y_TOUCH_TARGET",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.ACCESSIBILITY,
        title = "Touch target too small",
        description = "Touch targets below 48dp are hard to hit.",
        rationale = "Accessibility defects exclude users who rely on screen readers, switch access or large text.",
        badExample = "Modifier.size(24.dp).clickable {}",
        goodExample = "sizeIn(minWidth = 48.dp, minHeight = 48.dp)",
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
        val PATTERN: Regex = Regex("\\.size\\s*\\(\\s*(2[0-9]|3[0-9]|4[0-7])\\.dp\\s*\\)[^\\n]*clickable")
    }
}

/**
 * Font sizes must be sp to respect user font scale.
 */
public class ComposeA11yTextSizeSpRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "compose-a11y-text-size-sp",
        code = "COMPOSE_A11Y_TEXT_SIZE_SP",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.ACCESSIBILITY,
        title = "Font size in dp",
        description = "Font sizes must be sp to respect user font scale.",
        rationale = "Accessibility defects exclude users who rely on screen readers, switch access or large text.",
        badExample = "fontSize = 16.dp",
        goodExample = "fontSize = 16.sp",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "fontSize in dp ignores font scale")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("fontSize\\s*=\\s*\\d+(\\.\\d+)?\\.dp")
    }
}

/**
 * Line height should be sp like font size.
 */
public class ComposeA11yLineHeightSpRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "compose-a11y-line-height-sp",
        code = "COMPOSE_A11Y_LINE_HEIGHT_SP",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.ACCESSIBILITY,
        title = "Line height in dp",
        description = "Line height should be sp like font size.",
        rationale = "Accessibility defects exclude users who rely on screen readers, switch access or large text.",
        badExample = "lineHeight = 20.dp",
        goodExample = "lineHeight = 20.sp",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "lineHeight in dp")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("lineHeight\\s*=\\s*\\d+(\\.\\d+)?\\.dp")
    }
}

/**
 * Color-only state excludes color-blind users; add icon/text.
 */
public class ComposeA11yColorOnlyStateRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "compose-a11y-color-only-state",
        code = "COMPOSE_A11Y_COLOR_ONLY_STATE",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.ACCESSIBILITY,
        title = "State conveyed by color only",
        description = "Color-only state excludes color-blind users; add icon/text.",
        rationale = "Accessibility defects exclude users who rely on screen readers, switch access or large text.",
        badExample = "red/green dot only",
        goodExample = "dot plus label",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val matches = TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)
        if (matches.size <= 4) return
        val first = matches.first()
        context.report(
            descriptor,
            first.span(file),
            "Red/green state colors; add non-color cue (" + matches.size + " occurrences, limit 4)",
        )
    }

    private companion object {
        val PATTERN: Regex = Regex("Color\\.(Red|Green)\\b")
    }
}

/**
 * Section titles should be marked as headings.
 */
public class ComposeA11yHeadingSemanticsRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "compose-a11y-heading-semantics",
        code = "COMPOSE_A11Y_HEADING_SEMANTICS",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.ACCESSIBILITY,
        title = "Heading without semantics",
        description = "Section titles should be marked as headings.",
        rationale = "Accessibility defects exclude users who rely on screen readers, switch access or large text.",
        badExample = "Text(\"Settings\") as title",
        goodExample = "semantics { heading() }",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val masked = KotlinScanner.masked(file.text)
        if ("headline" in masked && "heading()" !in masked) {
            context.reportAt(
                descriptor,
                "headline",
                "Headline text without heading() semantics",
            )
        }
    }
}

/**
 * Status text changes should announce via liveRegion.
 */
public class ComposeA11yLiveRegionRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "compose-a11y-live-region",
        code = "COMPOSE_A11Y_LIVE_REGION",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.ACCESSIBILITY,
        title = "Dynamic text without live region",
        description = "Status text changes should announce via liveRegion.",
        rationale = "Accessibility defects exclude users who rely on screen readers, switch access or large text.",
        badExample = "Text(status) changing",
        goodExample = "semantics { liveRegion = Polite }",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val masked = KotlinScanner.masked(file.text)
        val dynamicText = "status" in masked.lowercase() ||
            "error" in masked.lowercase()
        if (dynamicText && "liveRegion" !in masked && "Text(" in masked) {
            context.reportFile(
                descriptor,
                "Dynamic status/error text without liveRegion semantics",
            )
        }
    }
}

/**
 * toggleable should declare Role.Switch/Checkbox.
 */
public class ComposeA11yToggleableRoleRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "compose-a11y-toggleable-role",
        code = "COMPOSE_A11Y_TOGGLEABLE_ROLE",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.ACCESSIBILITY,
        title = "toggleable without role",
        description = "toggleable should declare Role.Switch/Checkbox.",
        rationale = "Accessibility defects exclude users who rely on screen readers, switch access or large text.",
        badExample = "Modifier.toggleable(v) {}",
        goodExample = "toggleable(v, role = Role.Switch) {}",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "toggleable without role")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\.toggleable\\s*\\([^)]*\\)\\s*\\{")
    }
}

/**
 * selectable should declare Role.RadioButton/Tab.
 */
public class ComposeA11ySelectableRoleRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "compose-a11y-selectable-role",
        code = "COMPOSE_A11Y_SELECTABLE_ROLE",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.ACCESSIBILITY,
        title = "selectable without role",
        description = "selectable should declare Role.RadioButton/Tab.",
        rationale = "Accessibility defects exclude users who rely on screen readers, switch access or large text.",
        badExample = "Modifier.selectable(s) {}",
        goodExample = "selectable(s, role = Role.RadioButton) {}",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "selectable without role")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\.selectable\\s*\\([^)]*\\)\\s*\\{")
    }
}

/**
 * Custom progress needs progressBarRangeInfo semantics.
 */
public class ComposeA11yProgressSemanticsRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "compose-a11y-progress-semantics",
        code = "COMPOSE_A11Y_PROGRESS_SEMANTICS",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.ACCESSIBILITY,
        title = "Custom progress without semantics",
        description = "Custom progress needs progressBarRangeInfo semantics.",
        rationale = "Accessibility defects exclude users who rely on screen readers, switch access or large text.",
        badExample = "Canvas drawing progress arc",
        goodExample = "semantics { progressBarRangeInfo = ... }",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val masked = KotlinScanner.masked(file.text)
        if ("Canvas(" in masked &&
            "progress" in masked.lowercase() &&
            "progressBarRangeInfo" !in masked
        ) {
            context.reportAt(
                descriptor,
                "Canvas(",
                "Custom progress without progressBarRangeInfo",
            )
        }
    }
}

/**
 * Sliders need a label describing what they adjust.
 */
public class ComposeA11ySliderLabelRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "compose-a11y-slider-label",
        code = "COMPOSE_A11Y_SLIDER_LABEL",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.ACCESSIBILITY,
        title = "Slider without label",
        description = "Sliders need a label describing what they adjust.",
        rationale = "Accessibility defects exclude users who rely on screen readers, switch access or large text.",
        badExample = "Slider(value, onValueChange)",
        goodExample = "label Text + semantics",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val masked = KotlinScanner.masked(file.text)
        if ("Slider(" in masked && "contentDescription" !in masked) {
            context.reportAt(
                descriptor,
                "Slider(",
                "Slider without content description or label",
            )
        }
    }
}

/**
 * Text fields need visible labels, not only placeholders.
 */
public class ComposeA11yTextFieldLabelRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "compose-a11y-text-field-label",
        code = "COMPOSE_A11Y_TEXT_FIELD_LABEL",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.ACCESSIBILITY,
        title = "TextField without label",
        description = "Text fields need visible labels, not only placeholders.",
        rationale = "Accessibility defects exclude users who rely on screen readers, switch access or large text.",
        badExample = "TextField(value, onValueChange, placeholder = { Text(\"Name\") })",
        goodExample = "label = { Text(\"Name\") }",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val masked = KotlinScanner.masked(file.text)
        val pattern = Regex("""(OutlinedTextField|TextField)\s*\(([^)]*)\)""")
        for (match in pattern.findAll(masked)) {
            context.checkCancelled()
            if ("label" !in match.groupValues[2]) {
                context.report(
                    descriptor,
                    file.span(match.range.first, match.range.last + 1),
                    "TextField without label",
                )
            }
        }
    }
}

/**
 * Every Image needs an explicit description decision.
 */
public class ComposeA11yImageDecorativeRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "compose-a11y-image-decorative",
        code = "COMPOSE_A11Y_IMAGE_DECORATIVE",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.ACCESSIBILITY,
        title = "Image contentDescription decision",
        description = "Every Image needs an explicit description decision.",
        rationale = "Accessibility defects exclude users who rely on screen readers, switch access or large text.",
        badExample = "Image(painter, \"\")",
        goodExample = "null if decorative, text if meaningful",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Image with empty contentDescription")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("Image\\s*\\([^,]+,\\s*\\\"\\\"\\s*\\)")
    }
}

/**
 * Complex forms may need explicit focus traversal order.
 */
public class ComposeA11yFocusOrderRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "compose-a11y-focus-order",
        code = "COMPOSE_A11Y_FOCUS_ORDER",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.ACCESSIBILITY,
        title = "Custom focus order missing",
        description = "Complex forms may need explicit focus traversal order.",
        rationale = "Accessibility defects exclude users who rely on screen readers, switch access or large text.",
        badExample = "scattered fields",
        goodExample = "focusProperties { next = ... }",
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
            "Many text fields; verify focus order (" + matches.size + " occurrences, limit 6)",
        )
    }

    private companion object {
        val PATTERN: Regex = Regex("TextField\\s*\\(")
    }
}

/**
 * Text alpha below 0.6 usually fails contrast.
 */
public class ComposeA11yContrastAlphaRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "compose-a11y-contrast-alpha",
        code = "COMPOSE_A11Y_CONTRAST_ALPHA",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.ACCESSIBILITY,
        title = "Low alpha text",
        description = "Text alpha below 0.6 usually fails contrast.",
        rationale = "Accessibility defects exclude users who rely on screen readers, switch access or large text.",
        badExample = "color = Color.Black.copy(alpha = 0.4f)",
        goodExample = "alpha >= 0.6 or solid color",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Low-alpha color may fail contrast")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("copy\\s*\\(\\s*alpha\\s*=\\s*0\\.[0-5]\\d*f?\\s*\\)")
    }
}

/**
 * Infinite animations should respect reduce-motion settings.
 */
public class ComposeA11yAnimationNoReduceRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "compose-a11y-animation-no-reduce",
        code = "COMPOSE_A11Y_ANIMATION_NO_REDUCE",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.ACCESSIBILITY,
        title = "Animation without reduce-motion",
        description = "Infinite animations should respect reduce-motion settings.",
        rationale = "Accessibility defects exclude users who rely on screen readers, switch access or large text.",
        badExample = "rememberInfiniteTransition always",
        goodExample = "check animator duration scale",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val masked = KotlinScanner.masked(file.text)
        if ("rememberInfiniteTransition" in masked &&
            "durationScale" !in masked &&
            "reduceMotion" !in masked
        ) {
            context.reportAt(
                descriptor,
                "rememberInfiniteTransition",
                "Infinite animation without reduce-motion check",
            )
        }
    }
}

/**
 * Validation errors should be associated and announced.
 */
public class ComposeA11yErrorNotAnnouncedRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "compose-a11y-error-not-announced",
        code = "COMPOSE_A11Y_ERROR_NOT_ANNOUNCED",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.ACCESSIBILITY,
        title = "Error text not announced",
        description = "Validation errors should be associated and announced.",
        rationale = "Accessibility defects exclude users who rely on screen readers, switch access or large text.",
        badExample = "Text(error) below field",
        goodExample = "semantics error + liveRegion",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val masked = KotlinScanner.masked(file.text)
        if ("isError" in masked && "supportingText" !in masked) {
            context.reportAt(
                descriptor,
                "isError",
                "isError without supportingText error message",
            )
        }
    }
}

/**
 * Disabled alpha too low hides content entirely.
 */
public class ComposeA11yDisabledContrastRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "compose-a11y-disabled-contrast",
        code = "COMPOSE_A11Y_DISABLED_CONTRAST",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.ACCESSIBILITY,
        title = "Disabled content invisible",
        description = "Disabled alpha too low hides content entirely.",
        rationale = "Accessibility defects exclude users who rely on screen readers, switch access or large text.",
        badExample = "alpha(0.2f) on disabled",
        goodExample = "alpha around 0.38",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Very low alpha hides content")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\.alpha\\s*\\(\\s*0\\.[0-2]\\d*f?\\s*\\)")
    }
}

/**
 * All Compose accessibility rules in this file.
 */
public fun composeA11yRules(): List<ExpansionRule> = listOf(
    ComposeA11yIconNoDescRule(),
    ComposeA11yClickableNoRoleRule(),
    ComposeA11ySemanticsMergeRule(),
    ComposeA11yTouchTargetRule(),
    ComposeA11yTextSizeSpRule(),
    ComposeA11yLineHeightSpRule(),
    ComposeA11yColorOnlyStateRule(),
    ComposeA11yHeadingSemanticsRule(),
    ComposeA11yLiveRegionRule(),
    ComposeA11yToggleableRoleRule(),
    ComposeA11ySelectableRoleRule(),
    ComposeA11yProgressSemanticsRule(),
    ComposeA11ySliderLabelRule(),
    ComposeA11yTextFieldLabelRule(),
    ComposeA11yImageDecorativeRule(),
    ComposeA11yFocusOrderRule(),
    ComposeA11yContrastAlphaRule(),
    ComposeA11yAnimationNoReduceRule(),
    ComposeA11yErrorNotAnnouncedRule(),
    ComposeA11yDisabledContrastRule(),
)
