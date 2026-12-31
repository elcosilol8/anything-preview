package dev.rotalexdev.anything.preview.analysis.expansion

import dev.rotalexdev.anything.preview.analysis.AnalysisFile
import dev.rotalexdev.anything.preview.analysis.Severity

/*
 * drawable XML rules. Each rule is a descriptor plus a lexical check;
 * spans point at the offending text and quick fixes are offered only when
 * the replacement is mechanical and safe.
 */

/**
 * Vector drawable needs viewportWidth/Height to scale.
 */
public class DrawableVectorNoViewportRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "drawable-vector-no-viewport",
        code = "DRAWABLE_VECTOR_NO_VIEWPORT",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.RESOURCES,
        title = "Vector without viewport",
        description = "Vector drawable needs viewportWidth/Height to scale.",
        rationale = "Resource defects break localization, theming or build-time shrinking " +
            "and are cheap to fix at the source.",
        badExample = "<vector android:width> only",
        goodExample = "add viewport attributes",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        if ("<vector" !in file.text) return
        if ("viewportWidth" !in file.text || "viewportHeight" !in file.text) {
            context.reportAt(
                descriptor,
                "<vector",
                "Vector drawable missing viewport dimensions",
            )
        }
    }
}

/**
 * Hardcoded fill colors cannot follow theme; use ?attr or tint.
 */
public class DrawableVectorHardcodedColorRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "drawable-vector-hardcoded-color",
        code = "DRAWABLE_VECTOR_HARDCODED_COLOR",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.RESOURCES,
        title = "Hardcoded vector color",
        description = "Hardcoded fill colors cannot follow theme; use ?attr or tint.",
        rationale = "Resource defects break localization, theming or build-time shrinking " +
            "and are cheap to fix at the source.",
        badExample = "android:fillColor=\"#FF0000\"",
        goodExample = "?attr/colorPrimary or tint",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Hardcoded vector fill color")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("android:fillColor\\s*=\\s*\\\"#[0-9A-Fa-f]+\\\"")
    }
}

/**
 * Selector without a default item shows nothing in unmatched states.
 */
public class DrawableSelectorNoDefaultRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "drawable-selector-no-default",
        code = "DRAWABLE_SELECTOR_NO_DEFAULT",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.RESOURCES,
        title = "Selector without default",
        description = "Selector without a default item shows nothing in unmatched states.",
        rationale = "Resource defects break localization, theming or build-time shrinking " +
            "and are cheap to fix at the source.",
        badExample = "selector with only pressed",
        goodExample = "add default item last",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        if ("<selector" !in file.text) return
        val items = XmlScanner.tags(file.text).filter { it.name == "item" }
        val hasDefault = items.any { tag ->
            tag.attributes.none { it.name.startsWith("android:state_") }
        }
        if (items.isNotEmpty() && !hasDefault) {
            context.reportAt(
                descriptor,
                "<selector",
                "Selector without a default item",
            )
        }
    }
}

/**
 * Selector matches first item; default must be last.
 */
public class DrawableSelectorOrderRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "drawable-selector-order",
        code = "DRAWABLE_SELECTOR_ORDER",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.RESOURCES,
        title = "Selector default first",
        description = "Selector matches first item; default must be last.",
        rationale = "Resource defects break localization, theming or build-time shrinking " +
            "and are cheap to fix at the source.",
        badExample = "default item first",
        goodExample = "state items first, default last",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        if ("<selector" !in file.text) return
        val items = XmlScanner.tags(file.text).filter { it.name == "item" }
        if (items.size < 2) return
        val first = items.first()
        if (first.attributes.none { it.name.startsWith("android:state_") }) {
            context.report(
                descriptor,
                file.span(first.start, first.end),
                "Selector default item first shadows state items",
            )
        }
    }
}

/**
 * Layer items that code replaces need ids.
 */
public class DrawableLayerNoIdRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "drawable-layer-no-id",
        code = "DRAWABLE_LAYER_NO_ID",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.RESOURCES,
        title = "Layer item without id",
        description = "Layer items that code replaces need ids.",
        rationale = "Resource defects break localization, theming or build-time shrinking " +
            "and are cheap to fix at the source.",
        badExample = "<item android:drawable> in layer-list",
        goodExample = "android:id=\"@+id/...\"",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        if ("<layer-list" !in file.text) return
        val items = XmlScanner.tags(file.text).filter { it.name == "item" }
        if (items.size > 1 && items.none { it.attrValue("android:id") != null }) {
            context.reportAt(
                descriptor,
                "<layer-list",
                "Layer items without ids cannot be replaced at runtime",
            )
        }
    }
}

/**
 * Shape drawables without size collapse in some containers.
 */
public class DrawableShapeNoSizeRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "drawable-shape-no-size",
        code = "DRAWABLE_SHAPE_NO_SIZE",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.RESOURCES,
        title = "Shape without size",
        description = "Shape drawables without size collapse in some containers.",
        rationale = "Resource defects break localization, theming or build-time shrinking " +
            "and are cheap to fix at the source.",
        badExample = "<shape> without <size>",
        goodExample = "add intrinsic size",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        if ("<shape" !in file.text) return
        if ("<size" !in file.text) {
            context.reportAt(descriptor, "<shape", "Shape drawable without size")
        }
    }
}

/**
 * Mixed corner radii look accidental unless deliberate.
 */
public class DrawableCornersUnevenRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "drawable-corners-uneven",
        code = "DRAWABLE_CORNERS_UNEVEN",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.RESOURCES,
        title = "Uneven corner radii",
        description = "Mixed corner radii look accidental unless deliberate.",
        rationale = "Resource defects break localization, theming or build-time shrinking " +
            "and are cheap to fix at the source.",
        badExample = "topLeft 16dp bottomRight 2dp",
        goodExample = "uniform radius or documented",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        if ("<corners" !in file.text) return
        val corners = XmlScanner.tags(file.text).firstOrNull { it.name == "corners" }
            ?: return
        val radii = corners.attributes.map { it.value }.distinct()
        if (radii.size > 1) {
            context.report(
                descriptor,
                file.span(corners.start, corners.end),
                "Uneven corner radii: ${radii.joinToString()}",
            )
        }
    }
}

/**
 * Gradient colors should come from color resources.
 */
public class DrawableGradientHardcodedRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "drawable-gradient-hardcoded",
        code = "DRAWABLE_GRADIENT_HARDCODED",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.RESOURCES,
        title = "Hardcoded gradient colors",
        description = "Gradient colors should come from color resources.",
        rationale = "Resource defects break localization, theming or build-time shrinking " +
            "and are cheap to fix at the source.",
        badExample = "android:startColor=\"#123456\"",
        goodExample = "@color/...",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Hardcoded gradient color")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("android:(start|center|end)Color\\s*=\\s*\\\"#")
    }
}

/**
 * Ripple without mask bleeds outside rounded corners.
 */
public class DrawableRippleNoMaskRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "drawable-ripple-no-mask",
        code = "DRAWABLE_RIPPLE_NO_MASK",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.RESOURCES,
        title = "Ripple without mask",
        description = "Ripple without mask bleeds outside rounded corners.",
        rationale = "Resource defects break localization, theming or build-time shrinking " +
            "and are cheap to fix at the source.",
        badExample = "<ripple> without mask item",
        goodExample = "add mask item",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        if ("<ripple" !in file.text) return
        if ("@android:id/mask" !in file.text) {
            context.reportAt(
                descriptor,
                "<ripple",
                "Ripple without mask bleeds outside corners",
            )
        }
    }
}

/**
 * Bitmap drawable with gravity fill distorts; prefer nine-patch or vector.
 */
public class DrawableNinePatchInXmlRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "drawable-nine-patch-in-xml",
        code = "DRAWABLE_NINE_PATCH_IN_XML",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.RESOURCES,
        title = "Bitmap scaling in XML",
        description = "Bitmap drawable with gravity fill distorts; prefer nine-patch or vector.",
        rationale = "Resource defects break localization, theming or build-time shrinking " +
            "and are cheap to fix at the source.",
        badExample = "<bitmap android:gravity=\"fill\">",
        goodExample = "vector or nine-patch",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Bitmap gravity fill distorts")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("<bitmap[^>]*android:gravity\\s*=\\s*\\\"fill\\\"")
    }
}

/**
 * Negative insets clip touch feedback unexpectedly.
 */
public class DrawableInsetNegativeRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "drawable-inset-negative",
        code = "DRAWABLE_INSET_NEGATIVE",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.RESOURCES,
        title = "Negative inset",
        description = "Negative insets clip touch feedback unexpectedly.",
        rationale = "Resource defects break localization, theming or build-time shrinking " +
            "and are cheap to fix at the source.",
        badExample = "android:insetLeft=\"-4dp\"",
        goodExample = "positive inset",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Negative drawable inset")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("android:inset\\w*\\s*=\\s*\\\"-")
    }
}

/**
 * Animated-vector target name must exist in the vector.
 */
public class DrawableAnimatedVectorNoTargetRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "drawable-animated-vector-no-target",
        code = "DRAWABLE_ANIMATED_VECTOR_NO_TARGET",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.RESOURCES,
        title = "Animated vector target missing",
        description = "Animated-vector target name must exist in the vector.",
        rationale = "Resource defects break localization, theming or build-time shrinking " +
            "and are cheap to fix at the source.",
        badExample = "target name typo",
        goodExample = "match path/group name",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        if ("<animated-vector" !in file.text) return
        val targets = XmlScanner.tags(file.text)
            .filter { it.name == "target" }
            .mapNotNull { it.attrValue("android:name") }
        if (targets.isEmpty()) {
            context.reportAt(
                descriptor,
                "<animated-vector",
                "Animated vector without targets",
            )
        }
    }
}

/**
 * Text/background color selectors should define disabled state.
 */
public class DrawableColorStateNoDisabledRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "drawable-color-state-no-disabled",
        code = "DRAWABLE_COLOR_STATE_NO_DISABLED",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.RESOURCES,
        title = "Color selector missing disabled",
        description = "Text/background color selectors should define disabled state.",
        rationale = "Resource defects break localization, theming or build-time shrinking " +
            "and are cheap to fix at the source.",
        badExample = "selector without state_enabled=false",
        goodExample = "add disabled item",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        if ("<selector" !in file.text) return
        if ("state_enabled" !in file.text && "android:color" in file.text) {
            context.reportAt(
                descriptor,
                "<selector",
                "Color selector without disabled state",
            )
        }
    }
}

/**
 * Vectors with hundreds of paths inflate and render slowly.
 */
public class DrawableVectorTooManyPathsRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "drawable-vector-too-many-paths",
        code = "DRAWABLE_VECTOR_TOO_MANY_PATHS",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.RESOURCES,
        title = "Vector with many paths",
        description = "Vectors with hundreds of paths inflate and render slowly.",
        rationale = "Resource defects break localization, theming or build-time shrinking " +
            "and are cheap to fix at the source.",
        badExample = "300-path illustration",
        goodExample = "rasterize or simplify",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        if ("<vector" !in file.text) return
        val paths = XmlScanner.tags(file.text).count { it.name == "path" }
        if (paths > 100) {
            context.reportAt(
                descriptor,
                "<vector",
                "Vector with $paths paths; consider rasterizing",
            )
        }
    }
}

/**
 * Huge pathData strings bloat APK and parse time.
 */
public class DrawableVectorLongPathDataRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "drawable-vector-long-path-data",
        code = "DRAWABLE_VECTOR_LONG_PATH_DATA",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.RESOURCES,
        title = "Very long pathData",
        description = "Huge pathData strings bloat APK and parse time.",
        rationale = "Resource defects break localization, theming or build-time shrinking " +
            "and are cheap to fix at the source.",
        badExample = "10k-char pathData",
        goodExample = "simplify the path",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (tag in XmlScanner.tags(file.text)) {
            context.checkCancelled()
            val data = tag.attrValue("android:pathData") ?: continue
            if (data.length > 4000) {
                context.report(
                    descriptor,
                    file.span(tag.start, tag.end),
                    "pathData is ${data.length} chars; simplify",
                )
            }
        }
    }
}

/**
 * Adaptive icons need background and foreground layers.
 */
public class DrawableAdaptiveIconNoForegroundRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "drawable-adaptive-icon-no-foreground",
        code = "DRAWABLE_ADAPTIVE_ICON_NO_FOREGROUND",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.RESOURCES,
        title = "Adaptive icon missing layer",
        description = "Adaptive icons need background and foreground layers.",
        rationale = "Resource defects break localization, theming or build-time shrinking " +
            "and are cheap to fix at the source.",
        badExample = "only background",
        goodExample = "add foreground",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        if ("<adaptive-icon" !in file.text) return
        if ("<foreground" !in file.text || "<background" !in file.text) {
            context.reportAt(
                descriptor,
                "<adaptive-icon",
                "Adaptive icon missing foreground or background",
            )
        }
    }
}

/**
 * Android 13 themed icons use the monochrome layer.
 */
public class DrawableAdaptiveIconMonochromeRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "drawable-adaptive-icon-monochrome",
        code = "DRAWABLE_ADAPTIVE_ICON_MONOCHROME",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.RESOURCES,
        title = "Adaptive icon without monochrome",
        description = "Android 13 themed icons use the monochrome layer.",
        rationale = "Resource defects break localization, theming or build-time shrinking " +
            "and are cheap to fix at the source.",
        badExample = "no monochrome layer",
        goodExample = "add monochrome",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        if ("<adaptive-icon" !in file.text) return
        if ("<monochrome" !in file.text) {
            context.reportAt(
                descriptor,
                "<adaptive-icon",
                "Adaptive icon without monochrome layer for themed icons",
            )
        }
    }
}

/**
 * Transition drawables need crossfade settings reviewed.
 */
public class DrawableTransitionNoCrossfadeRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "drawable-transition-no-crossfade",
        code = "DRAWABLE_TRANSITION_NO_CROSSFADE",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.RESOURCES,
        title = "Transition drawable timing",
        description = "Transition drawables need crossfade settings reviewed.",
        rationale = "Resource defects break localization, theming or build-time shrinking " +
            "and are cheap to fix at the source.",
        badExample = "<transition> default",
        goodExample = "android:crossFadeEnabled",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        if ("<transition" !in file.text) return
        if ("crossFade" !in file.text) {
            context.reportAt(
                descriptor,
                "<transition",
                "Transition drawable without explicit crossfade",
            )
        }
    }
}

/**
 * Level-list maxLevel gaps show blank drawables.
 */
public class DrawableLevelListRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "drawable-level-list",
        code = "DRAWABLE_LEVEL_LIST",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.RESOURCES,
        title = "Level list gaps",
        description = "Level-list maxLevel gaps show blank drawables.",
        rationale = "Resource defects break localization, theming or build-time shrinking " +
            "and are cheap to fix at the source.",
        badExample = "levels 0 and 100 only",
        goodExample = "cover the range",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        if ("<level-list" !in file.text) return
        val levels = XmlScanner.tags(file.text)
            .filter { it.name == "item" }
            .mapNotNull { it.attrValue("android:maxLevel")?.toIntOrNull() }
        if (levels.isNotEmpty() && levels.max() < 10000) {
            context.reportAt(
                descriptor,
                "<level-list",
                "Level list max is ${levels.max()}; verify coverage",
            )
        }
    }
}

/**
 * Clip drawable without gravity clips from the wrong edge.
 */
public class DrawableClipGravityRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "drawable-clip-gravity",
        code = "DRAWABLE_CLIP_GRAVITY",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.RESOURCES,
        title = "Clip drawable gravity",
        description = "Clip drawable without gravity clips from the wrong edge.",
        rationale = "Resource defects break localization, theming or build-time shrinking " +
            "and are cheap to fix at the source.",
        badExample = "<clip> no gravity",
        goodExample = "android:gravity=\"left\"",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        if ("<clip" !in file.text) return
        if ("android:gravity" !in file.text) {
            context.reportAt(
                descriptor,
                "<clip",
                "Clip drawable without gravity",
            )
        }
    }
}

/**
 * All drawable XML rules in this file.
 */
public fun drawableRules(): List<ExpansionRule> = listOf(
    DrawableVectorNoViewportRule(),
    DrawableVectorHardcodedColorRule(),
    DrawableSelectorNoDefaultRule(),
    DrawableSelectorOrderRule(),
    DrawableLayerNoIdRule(),
    DrawableShapeNoSizeRule(),
    DrawableCornersUnevenRule(),
    DrawableGradientHardcodedRule(),
    DrawableRippleNoMaskRule(),
    DrawableNinePatchInXmlRule(),
    DrawableInsetNegativeRule(),
    DrawableAnimatedVectorNoTargetRule(),
    DrawableColorStateNoDisabledRule(),
    DrawableVectorTooManyPathsRule(),
    DrawableVectorLongPathDataRule(),
    DrawableAdaptiveIconNoForegroundRule(),
    DrawableAdaptiveIconMonochromeRule(),
    DrawableTransitionNoCrossfadeRule(),
    DrawableLevelListRule(),
    DrawableClipGravityRule(),
)
