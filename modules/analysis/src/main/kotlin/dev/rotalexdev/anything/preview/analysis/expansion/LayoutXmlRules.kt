package dev.rotalexdev.anything.preview.analysis.expansion

import dev.rotalexdev.anything.preview.analysis.AnalysisFile
import dev.rotalexdev.anything.preview.analysis.QuickFix
import dev.rotalexdev.anything.preview.analysis.Severity
import dev.rotalexdev.anything.preview.analysis.TextEdit

/*
 * layout (XML) rules. Each rule is a descriptor plus a lexical check;
 * spans point at the offending text and quick fixes are offered only when
 * the replacement is mechanical and safe.
 */

/**
 * View has no android:layout_width; the resource compiler requires it.
 */
public class LayoutMissingWidthRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "layout-missing-width",
        code = "LAYOUT_MISSING_WIDTH",
        severity = severityOverride ?: Severity.ERROR,
        category = RuleCategory.LAYOUT,
        title = "Missing layout_width",
        description = "View has no android:layout_width; the resource compiler requires it.",
        rationale = "Layout defects cause overdraw, clipped content or fragile hierarchies " +
            "that break on other screen sizes.",
        badExample = "<TextView android:layout_height=\"wrap_content\" />",
        goodExample = "<TextView android:layout_width=\"wrap_content\" android:layout_height=\"wrap_content\" />",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (tag in XmlScanner.tags(file.text)) {
            context.checkCancelled()
            if (tag.isEndTag) continue
            if (tag.hasAttr("layout_width")) continue
            val span = tag.span(file)
            val insertAt = tag.attributeInsertOffset
            val fix = QuickFix(
                title = "Add layout_width",
                edits = listOf(
                    TextEdit(
                        file.span(insertAt, insertAt),
                        " android:layout_width=\"wrap_content\"",
                    ),
                ),
            )
            context.report(descriptor, span, "View is missing android:layout_width", fix)
        }
    }
}

/**
 * View has no android:layout_height; the resource compiler requires it.
 */
public class LayoutMissingHeightRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "layout-missing-height",
        code = "LAYOUT_MISSING_HEIGHT",
        severity = severityOverride ?: Severity.ERROR,
        category = RuleCategory.LAYOUT,
        title = "Missing layout_height",
        description = "View has no android:layout_height; the resource compiler requires it.",
        rationale = "Layout defects cause overdraw, clipped content or fragile hierarchies " +
            "that break on other screen sizes.",
        badExample = "<TextView android:layout_width=\"wrap_content\" />",
        goodExample = "<TextView android:layout_width=\"wrap_content\" android:layout_height=\"wrap_content\" />",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (tag in XmlScanner.tags(file.text)) {
            context.checkCancelled()
            if (tag.isEndTag) continue
            if (tag.hasAttr("layout_height")) continue
            val span = tag.span(file)
            val insertAt = tag.attributeInsertOffset
            val fix = QuickFix(
                title = "Add layout_height",
                edits = listOf(
                    TextEdit(
                        file.span(insertAt, insertAt),
                        " android:layout_height=\"wrap_content\"",
                    ),
                ),
            )
            context.report(descriptor, span, "View is missing android:layout_height", fix)
        }
    }
}

/**
 * AbsoluteLayout positions children by pixels and breaks on other screen sizes.
 */
public class LayoutAbsoluteLayoutRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "layout-absolute-layout",
        code = "LAYOUT_ABSOLUTE_LAYOUT",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.LAYOUT,
        title = "AbsoluteLayout used",
        description = "AbsoluteLayout positions children by pixels and breaks on other screen sizes.",
        rationale = "Layout defects cause overdraw, clipped content or fragile hierarchies " +
            "that break on other screen sizes.",
        badExample = "<AbsoluteLayout>",
        goodExample = "<ConstraintLayout>",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(file.text, PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "AbsoluteLayout is deprecated; use ConstraintLayout")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("<AbsoluteLayout\\b")
    }
}

/**
 * RelativeLayout measures children twice; ConstraintLayout is flatter and faster.
 */
public class LayoutRelativeLayoutRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "layout-relative-layout",
        code = "LAYOUT_RELATIVE_LAYOUT",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.LAYOUT,
        title = "RelativeLayout used",
        description = "RelativeLayout measures children twice; ConstraintLayout is flatter and faster.",
        rationale = "Layout defects cause overdraw, clipped content or fragile hierarchies " +
            "that break on other screen sizes.",
        badExample = "<RelativeLayout>",
        goodExample = "<ConstraintLayout>",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(file.text, PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Prefer ConstraintLayout over RelativeLayout")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("<RelativeLayout\\b")
    }
}

/**
 * layout_weight only distributes space correctly when the weighted dimension is 0dp.
 */
public class LayoutWeightWithoutZeroRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "layout-weight-without-zero",
        code = "LAYOUT_WEIGHT_WITHOUT_ZERO",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.LAYOUT,
        title = "layout_weight without 0dp size",
        description = "layout_weight only distributes space correctly when the weighted dimension is 0dp.",
        rationale = "Layout defects cause overdraw, clipped content or fragile hierarchies " +
            "that break on other screen sizes.",
        badExample = "android:layout_width=\"wrap_content\" android:layout_weight=\"1\"",
        goodExample = "android:layout_width=\"0dp\" android:layout_weight=\"1\"",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (tag in XmlScanner.tags(file.text)) {
            context.checkCancelled()
            if (tag.isEndTag || !tag.hasAttr("layout_weight")) continue
            val width = tag.attrValue("layout_width")
            val height = tag.attrValue("layout_height")
            if (width != "0dp" && height != "0dp") {
                context.report(
                    descriptor,
                    tag.span(file),
                    "layout_weight requires 0dp on the weighted dimension",
                )
            }
        }
    }
}

/**
 * Nested LinearLayouts with weights cause exponential measure passes.
 */
public class LayoutNestedWeightsRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "layout-nested-weights",
        code = "LAYOUT_NESTED_WEIGHTS",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.LAYOUT,
        title = "Nested layout weights",
        description = "Nested LinearLayouts with weights cause exponential measure passes.",
        rationale = "Layout defects cause overdraw, clipped content or fragile hierarchies " +
            "that break on other screen sizes.",
        badExample = "LinearLayout with weight inside weighted LinearLayout",
        goodExample = "flatten with ConstraintLayout",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val tags = XmlScanner.tags(file.text)
        var weightedDepth = 0
        for (tag in tags) {
            context.checkCancelled()
            if (tag.isEndTag) {
                if (tag.localName == "LinearLayout" && weightedDepth > 0) weightedDepth--
                continue
            }
            if (tag.localName == "LinearLayout" && tag.hasAttr("layout_weight")) {
                weightedDepth++
                if (weightedDepth > 1) {
                    context.report(
                        descriptor,
                        tag.span(file),
                        "Nested weighted LinearLayout causes exponential measure cost",
                    )
                }
            }
        }
    }
}

/**
 * View hierarchy deeper than 10 levels hurts measure/layout performance.
 */
public class LayoutDeepHierarchyRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "layout-deep-hierarchy",
        code = "LAYOUT_DEEP_HIERARCHY",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.LAYOUT,
        title = "Layout hierarchy too deep",
        description = "View hierarchy deeper than 10 levels hurts measure/layout performance.",
        rationale = "Layout defects cause overdraw, clipped content or fragile hierarchies " +
            "that break on other screen sizes.",
        badExample = "12 nested containers",
        goodExample = "flatten below 10 levels",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val depth = XmlScanner.maxDepth(file.text)
        if (depth > 10) {
            context.reportFile(
                descriptor,
                "Layout hierarchy is $depth levels deep (limit 10)",
            )
        }
    }
}

/**
 * A ScrollView child with match_parent height defeats scrolling measurement.
 */
public class LayoutScrollviewMatchParentChildRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "layout-scrollview-match-parent-child",
        code = "LAYOUT_SCROLLVIEW_MATCH_PARENT_CHILD",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.LAYOUT,
        title = "match_parent inside ScrollView",
        description = "A ScrollView child with match_parent height defeats scrolling measurement.",
        rationale = "Layout defects cause overdraw, clipped content or fragile hierarchies " +
            "that break on other screen sizes.",
        badExample = "<ScrollView><LinearLayout android:layout_height=\"match_parent\" /></ScrollView>",
        goodExample = "android:layout_height=\"wrap_content\"",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(file.text, PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "ScrollView child should use wrap_content height")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("<ScrollView[\\s\\S]{0,400}?layout_height=\\\"match_parent\\\"")
    }
}

/**
 * ScrollView inside ScrollView breaks touch scrolling and measurement.
 */
public class LayoutNestedScrollviewRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "layout-nested-scrollview",
        code = "LAYOUT_NESTED_SCROLLVIEW",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.LAYOUT,
        title = "Nested ScrollView",
        description = "ScrollView inside ScrollView breaks touch scrolling and measurement.",
        rationale = "Layout defects cause overdraw, clipped content or fragile hierarchies " +
            "that break on other screen sizes.",
        badExample = "<ScrollView><ScrollView /></ScrollView>",
        goodExample = "single scrolling container or RecyclerView",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val matches = TextSearch.findAll(file.text, PATTERN)
        if (matches.size <= 1) return
        val first = matches.first()
        context.report(
            descriptor,
            first.span(file),
            "Multiple scrolling containers in one layout (" + matches.size + " occurrences, limit 1)",
        )
    }

    private companion object {
        val PATTERN: Regex = Regex("<(ScrollView|NestedScrollView)\\b")
    }
}

/**
 * Hardcoded dp value is not a multiple of 4, off the spacing grid.
 */
public class LayoutHardcodedDpNotMultipleRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "layout-hardcoded-dp-not-multiple",
        code = "LAYOUT_HARDCODED_DP_NOT_MULTIPLE",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.LAYOUT,
        title = "Dimension not on 4dp grid",
        description = "Hardcoded dp value is not a multiple of 4, off the spacing grid.",
        rationale = "Layout defects cause overdraw, clipped content or fragile hierarchies " +
            "that break on other screen sizes.",
        badExample = "android:layout_margin=\"13dp\"",
        goodExample = "android:layout_margin=\"12dp\" or @dimen",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (tag in XmlScanner.tags(file.text)) {
            context.checkCancelled()
            if (tag.isEndTag) continue
            for (attribute in tag.attributes) {
                val match = DP_PATTERN.matchEntire(attribute.value) ?: continue
                val value = match.groupValues[1].toIntOrNull() ?: continue
                if (value % 4 != 0) {
                    context.report(
                        descriptor,
                        file.span(attribute.valueStart, attribute.valueEnd),
                        "Dimension ${value}dp is not a multiple of 4dp",
                    )
                }
            }
        }
    }

    private companion object {
        val DP_PATTERN: Regex = Regex("""(\d+)dp""")
    }
}

/**
 * Dimension uses px instead of dp/sp, so it does not scale with density.
 */
public class LayoutPixelDimensionRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "layout-pixel-dimension",
        code = "LAYOUT_PIXEL_DIMENSION",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.LAYOUT,
        title = "Dimension in px",
        description = "Dimension uses px instead of dp/sp, so it does not scale with density.",
        rationale = "Layout defects cause overdraw, clipped content or fragile hierarchies " +
            "that break on other screen sizes.",
        badExample = "android:layout_width=\"100px\"",
        goodExample = "android:layout_width=\"100dp\"",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(file.text, PATTERN)) {
            context.checkCancelled()
            context.report(
                descriptor,
                match.span(file),
                "Dimension in px does not scale with screen density; use dp/sp",
            )
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\\"(\\d+)px\\\"")
    }
}

/**
 * Negative margins usually paper over a hierarchy problem and clip on other devices.
 */
public class LayoutNegativeMarginRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "layout-negative-margin",
        code = "LAYOUT_NEGATIVE_MARGIN",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.LAYOUT,
        title = "Negative margin",
        description = "Negative margins usually paper over a hierarchy problem and clip on other devices.",
        rationale = "Layout defects cause overdraw, clipped content or fragile hierarchies " +
            "that break on other screen sizes.",
        badExample = "android:layout_marginTop=\"-8dp\"",
        goodExample = "restructure the hierarchy",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(file.text, PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Negative margin is fragile; restructure the hierarchy")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("layout_margin\\w*=\\\"-\\d+dp\\\"")
    }
}

/**
 * The same android:id is declared twice in one layout.
 */
public class LayoutDuplicateIdRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "layout-duplicate-id",
        code = "LAYOUT_DUPLICATE_ID",
        severity = severityOverride ?: Severity.ERROR,
        category = RuleCategory.LAYOUT,
        title = "Duplicate view id",
        description = "The same android:id is declared twice in one layout.",
        rationale = "Layout defects cause overdraw, clipped content or fragile hierarchies " +
            "that break on other screen sizes.",
        badExample = "two views with @+id/title",
        goodExample = "unique ids per layout",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val seen = HashSet<String>()
        for ((id, tag) in XmlScanner.declaredIds(file.text)) {
            context.checkCancelled()
            if (!seen.add(id)) {
                context.report(
                    descriptor,
                    tag.span(file),
                    "Duplicate android:id \"@+id/$id\" in one layout",
                )
            }
        }
    }
}

/**
 * android:id should be snake_case to match resource naming conventions.
 */
public class LayoutIdNotSnakeRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "layout-id-not-snake",
        code = "LAYOUT_ID_NOT_SNAKE",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.LAYOUT,
        title = "View id not snake_case",
        description = "android:id should be snake_case to match resource naming conventions.",
        rationale = "Layout defects cause overdraw, clipped content or fragile hierarchies " +
            "that break on other screen sizes.",
        badExample = "@+id/myTitle",
        goodExample = "@+id/my_title",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(file.text, PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "View id " + match.group(1) + " should be snake_case")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("@\\+id/([A-Za-z]*[A-Z][A-Za-z0-9_]*)")
    }
}

/**
 * Child of ConstraintLayout has no horizontal constraint and will jump to 0,0 at runtime.
 */
public class LayoutConstraintMissingHorizontalRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "layout-constraint-missing-horizontal",
        code = "LAYOUT_CONSTRAINT_MISSING_HORIZONTAL",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.LAYOUT,
        title = "Missing horizontal constraint",
        description = "Child of ConstraintLayout has no horizontal constraint and will jump to 0,0 at runtime.",
        rationale = "Layout defects cause overdraw, clipped content or fragile hierarchies " +
            "that break on other screen sizes.",
        badExample = "only layout_constraintTop_toTopOf set",
        goodExample = "add start/end constraints",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        if ("ConstraintLayout" !in file.text) return
        for (tag in XmlScanner.tags(file.text)) {
            context.checkCancelled()
            if (tag.isEndTag) continue
            val hasAny = tag.attributes.any { it.name.startsWith("layout_constraint") }
            if (!hasAny) continue
            val horizontal = tag.attributes.any {
                it.name.contains("Start_") ||
                    it.name.contains("End_") ||
                    it.name.contains("Left_") ||
                    it.name.contains("Right_")
            }
            if (!horizontal) {
                context.report(
                    descriptor,
                    tag.span(file),
                    "${tag.localName} has no horizontal constraint",
                )
            }
        }
    }
}

/**
 * Child of ConstraintLayout has no vertical constraint and will jump to 0,0 at runtime.
 */
public class LayoutConstraintMissingVerticalRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "layout-constraint-missing-vertical",
        code = "LAYOUT_CONSTRAINT_MISSING_VERTICAL",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.LAYOUT,
        title = "Missing vertical constraint",
        description = "Child of ConstraintLayout has no vertical constraint and will jump to 0,0 at runtime.",
        rationale = "Layout defects cause overdraw, clipped content or fragile hierarchies " +
            "that break on other screen sizes.",
        badExample = "only layout_constraintStart_toStartOf set",
        goodExample = "add top/bottom constraints",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        if ("ConstraintLayout" !in file.text) return
        for (tag in XmlScanner.tags(file.text)) {
            context.checkCancelled()
            if (tag.isEndTag) continue
            val hasAny = tag.attributes.any { it.name.startsWith("layout_constraint") }
            if (!hasAny) continue
            val vertical = tag.attributes.any {
                it.name.contains("Top_") ||
                    it.name.contains("Bottom_") ||
                    it.name.contains("Baseline_")
            }
            if (!vertical) {
                context.report(
                    descriptor,
                    tag.span(file),
                    "${tag.localName} has no vertical constraint",
                )
            }
        }
    }
}

/**
 * layout_constraint*_bias must be between 0 and 1.
 */
public class LayoutBiasOutOfRangeRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "layout-bias-out-of-range",
        code = "LAYOUT_BIAS_OUT_OF_RANGE",
        severity = severityOverride ?: Severity.ERROR,
        category = RuleCategory.LAYOUT,
        title = "Constraint bias out of range",
        description = "layout_constraint*_bias must be between 0 and 1.",
        rationale = "Layout defects cause overdraw, clipped content or fragile hierarchies " +
            "that break on other screen sizes.",
        badExample = "layout_constraintHorizontal_bias=\"1.5\"",
        goodExample = "layout_constraintHorizontal_bias=\"0.5\"",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (tag in XmlScanner.tags(file.text)) {
            context.checkCancelled()
            if (tag.isEndTag) continue
            for (attrName in listOf(
                "layout_constraintHorizontal_bias",
                "layout_constraintVertical_bias",
            )) {
                val value = tag.attrValue(attrName)?.toFloatOrNull() ?: continue
                if (value < 0f || value > 1f) {
                    context.report(
                        descriptor,
                        tag.span(file),
                        "$attrName=$value is outside 0..1",
                    )
                }
            }
        }
    }
}

/**
 * layout_constraintGuide_percent must be between 0 and 1.
 */
public class LayoutGuidelinePercentRangeRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "layout-guideline-percent-range",
        code = "LAYOUT_GUIDELINE_PERCENT_RANGE",
        severity = severityOverride ?: Severity.ERROR,
        category = RuleCategory.LAYOUT,
        title = "Guideline percent out of range",
        description = "layout_constraintGuide_percent must be between 0 and 1.",
        rationale = "Layout defects cause overdraw, clipped content or fragile hierarchies " +
            "that break on other screen sizes.",
        badExample = "app:layout_constraintGuide_percent=\"1.2\"",
        goodExample = "app:layout_constraintGuide_percent=\"0.5\"",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (tag in XmlScanner.tags(file.text)) {
            context.checkCancelled()
            if (tag.isEndTag) continue
            val attribute = tag.attr("layout_constraintGuide_percent") ?: continue
            if (!VALUE_PATTERN.matches(attribute.value)) continue
            val span = file.span(attribute.valueStart, attribute.valueEnd)
            context.report(descriptor, span, "Guideline percent must be between 0 and 1")
        }
    }

    private companion object {
        val VALUE_PATTERN: Regex = Regex("(1\\.[1-9]\\d*|[2-9]\\d*(\\.\\d+)?|-\\d+(\\.\\d+)?)")
    }
}

/**
 * <include> without android:id makes the included root hard to reference or override.
 */
public class LayoutIncludeNoIdRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "layout-include-no-id",
        code = "LAYOUT_INCLUDE_NO_ID",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.LAYOUT,
        title = "include without id",
        description = "<include> without android:id makes the included root hard to reference or override.",
        rationale = "Layout defects cause overdraw, clipped content or fragile hierarchies " +
            "that break on other screen sizes.",
        badExample = "<include layout=\"@layout/header\" />",
        goodExample = "<include android:id=\"@+id/header\" layout=\"@layout/header\" />",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (tag in XmlScanner.tags(file.text)) {
            context.checkCancelled()
            if (tag.isEndTag || tag.localName != "include") continue
            if (tag.hasAttr("id")) continue
            val span = tag.span(file)
            val insertAt = tag.attributeInsertOffset
            val fix = QuickFix(
                title = "Add id",
                edits = listOf(
                    TextEdit(
                        file.span(insertAt, insertAt),
                        " android:id=\"@+id/included\"",
                    ),
                ),
            )
            context.report(descriptor, span, "<include> should declare android:id", fix)
        }
    }
}

/**
 * <merge> cannot carry layout_width/layout_height; they are ignored.
 */
public class LayoutMergeWithParamsRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "layout-merge-with-params",
        code = "LAYOUT_MERGE_WITH_PARAMS",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.LAYOUT,
        title = "merge root with layout params",
        description = "<merge> cannot carry layout_width/layout_height; they are ignored.",
        rationale = "Layout defects cause overdraw, clipped content or fragile hierarchies " +
            "that break on other screen sizes.",
        badExample = "<merge android:layout_width=\"match_parent\">",
        goodExample = "<merge>",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (tag in XmlScanner.tagsNamed(file.text, "merge")) {
            context.checkCancelled()
            if (tag.hasAttr("layout_width") || tag.hasAttr("layout_height")) {
                context.report(
                    descriptor,
                    tag.span(file),
                    "<merge> ignores layout params; remove them",
                )
            }
        }
    }
}

/**
 * ViewStub without android:inflatedId forces findViewById gymnastics after inflation.
 */
public class LayoutViewstubNoInflatedIdRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "layout-viewstub-no-inflated-id",
        code = "LAYOUT_VIEWSTUB_NO_INFLATED_ID",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.LAYOUT,
        title = "ViewStub without inflatedId",
        description = "ViewStub without android:inflatedId forces findViewById gymnastics after inflation.",
        rationale = "Layout defects cause overdraw, clipped content or fragile hierarchies " +
            "that break on other screen sizes.",
        badExample = "<ViewStub android:layout=\"@layout/extra\" />",
        goodExample = "<ViewStub android:inflatedId=\"@+id/extra\" android:layout=\"@layout/extra\" />",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (tag in XmlScanner.tags(file.text)) {
            context.checkCancelled()
            if (tag.isEndTag || tag.localName != "ViewStub") continue
            if (tag.hasAttr("inflatedId")) continue
            val span = tag.span(file)
            val insertAt = tag.attributeInsertOffset
            val fix = QuickFix(
                title = "Add inflatedId",
                edits = listOf(
                    TextEdit(
                        file.span(insertAt, insertAt),
                        " android:inflatedId=\"@+id/inflated\"",
                    ),
                ),
            )
            context.report(descriptor, span, "ViewStub should declare android:inflatedId", fix)
        }
    }
}

/**
 * <Space> is usually replaceable by margins or ConstraintLayout guidelines.
 */
public class LayoutSpaceViewRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "layout-space-view",
        code = "LAYOUT_SPACE_VIEW",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.LAYOUT,
        title = "Space view used",
        description = "<Space> is usually replaceable by margins or ConstraintLayout guidelines.",
        rationale = "Layout defects cause overdraw, clipped content or fragile hierarchies " +
            "that break on other screen sizes.",
        badExample = "<Space android:layout_width=\"16dp\" />",
        goodExample = "android:layout_marginStart=\"16dp\"",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(file.text, PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Prefer margins/guidelines over <Space> views")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("<Space\\b")
    }
}

/**
 * android:elevation without a background draws no shadow on most views.
 */
public class LayoutElevationNoBackgroundRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "layout-elevation-no-background",
        code = "LAYOUT_ELEVATION_NO_BACKGROUND",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.LAYOUT,
        title = "Elevation without background",
        description = "android:elevation without a background draws no shadow on most views.",
        rationale = "Layout defects cause overdraw, clipped content or fragile hierarchies " +
            "that break on other screen sizes.",
        badExample = "android:elevation=\"8dp\" alone",
        goodExample = "add android:background",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (tag in XmlScanner.tags(file.text)) {
            context.checkCancelled()
            if (tag.isEndTag) continue
            if (tag.hasAttr("elevation") && !tag.hasAttr("background")) {
                context.report(
                    descriptor,
                    tag.span(file),
                    "android:elevation without android:background draws no shadow",
                )
            }
        }
    }
}

/**
 * RecyclerView in XML without app:layoutManager needs code setup that previews cannot see.
 */
public class LayoutRecyclerviewNoLayoutManagerRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "layout-recyclerview-no-layout-manager",
        code = "LAYOUT_RECYCLERVIEW_NO_LAYOUT_MANAGER",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.LAYOUT,
        title = "RecyclerView without layoutManager",
        description = "RecyclerView in XML without app:layoutManager needs code setup that previews cannot see.",
        rationale = "Layout defects cause overdraw, clipped content or fragile hierarchies " +
            "that break on other screen sizes.",
        badExample = "<androidx.recyclerview.widget.RecyclerView />",
        goodExample = "app:layoutManager=\"androidx.recyclerview.widget.LinearLayoutManager\"",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (tag in XmlScanner.tags(file.text)) {
            context.checkCancelled()
            if (tag.isEndTag) continue
            if (!tag.localName.endsWith("RecyclerView")) continue
            if (tag.hasAttr("layoutManager")) continue
            context.report(
                descriptor,
                tag.span(file),
                "RecyclerView declares no app:layoutManager",
            )
        }
    }
}

/**
 * LinearLayout defaults to horizontal; declaring orientation avoids surprises.
 */
public class LayoutOrientationMissingRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "layout-orientation-missing",
        code = "LAYOUT_ORIENTATION_MISSING",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.LAYOUT,
        title = "LinearLayout orientation missing",
        description = "LinearLayout defaults to horizontal; declaring orientation avoids surprises.",
        rationale = "Layout defects cause overdraw, clipped content or fragile hierarchies " +
            "that break on other screen sizes.",
        badExample = "<LinearLayout>",
        goodExample = "<LinearLayout android:orientation=\"vertical\">",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (tag in XmlScanner.tags(file.text)) {
            context.checkCancelled()
            if (tag.isEndTag || tag.localName != "LinearLayout") continue
            if (tag.hasAttr("orientation")) continue
            val span = tag.span(file)
            val insertAt = tag.attributeInsertOffset
            val fix = QuickFix(
                title = "Add orientation",
                edits = listOf(
                    TextEdit(
                        file.span(insertAt, insertAt),
                        " android:orientation=\"vertical\"",
                    ),
                ),
            )
            context.report(descriptor, span, "LinearLayout should declare android:orientation explicitly", fix)
        }
    }
}

/**
 * List item root with match_parent height breaks item measurement in RecyclerView.
 */
public class LayoutRootMatchParentItemRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "layout-root-match-parent-item",
        code = "LAYOUT_ROOT_MATCH_PARENT_ITEM",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.LAYOUT,
        title = "Item root match_parent height",
        description = "List item root with match_parent height breaks item measurement in RecyclerView.",
        rationale = "Layout defects cause overdraw, clipped content or fragile hierarchies " +
            "that break on other screen sizes.",
        badExample = "item root layout_height=match_parent",
        goodExample = "layout_height=wrap_content",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        if (!file.path.contains("item")) return
        val root = XmlScanner.tags(file.text).firstOrNull { !it.isEndTag } ?: return
        if (root.attrValue("layout_height") == "match_parent") {
            context.report(
                descriptor,
                root.span(file),
                "Item layout root should use wrap_content height",
            )
        }
    }
}

/**
 * Hardcoded width above 360dp overflows small phones; use constraints or maxWidth.
 */
public class LayoutHardcodedWidthLargeRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "layout-hardcoded-width-large",
        code = "LAYOUT_HARDCODED_WIDTH_LARGE",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.LAYOUT,
        title = "Very large hardcoded width",
        description = "Hardcoded width above 360dp overflows small phones; use constraints or maxWidth.",
        rationale = "Layout defects cause overdraw, clipped content or fragile hierarchies " +
            "that break on other screen sizes.",
        badExample = "android:layout_width=\"480dp\"",
        goodExample = "android:layout_width=\"0dp\" with constraints",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (tag in XmlScanner.tags(file.text)) {
            context.checkCancelled()
            if (tag.isEndTag) continue
            val value = tag.attrValue("layout_width") ?: continue
            val dp = value.removeSuffix("dp").toFloatOrNull() ?: continue
            if (value.endsWith("dp") && dp > 360f) {
                context.report(
                    descriptor,
                    tag.span(file),
                    "Hardcoded width ${dp}dp overflows small screens",
                )
            }
        }
    }
}

/**
 * layout_marginLeft/Right breaks RTL; use layout_marginStart/End.
 */
public class LayoutLeftRightMarginRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "layout-left-right-margin",
        code = "LAYOUT_LEFT_RIGHT_MARGIN",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.LAYOUT,
        title = "Left/right margin instead of start/end",
        description = "layout_marginLeft/Right breaks RTL; use layout_marginStart/End.",
        rationale = "Layout defects cause overdraw, clipped content or fragile hierarchies " +
            "that break on other screen sizes.",
        badExample = "android:layout_marginLeft=\"16dp\"",
        goodExample = "android:layout_marginStart=\"16dp\"",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(file.text, PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Use layout_marginStart/End for RTL support")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("layout_margin(Left|Right)=")
    }
}

/**
 * paddingLeft/Right breaks RTL; use paddingStart/End.
 */
public class LayoutPaddingLeftRightRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "layout-padding-left-right",
        code = "LAYOUT_PADDING_LEFT_RIGHT",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.LAYOUT,
        title = "Left/right padding instead of start/end",
        description = "paddingLeft/Right breaks RTL; use paddingStart/End.",
        rationale = "Layout defects cause overdraw, clipped content or fragile hierarchies " +
            "that break on other screen sizes.",
        badExample = "android:paddingLeft=\"16dp\"",
        goodExample = "android:paddingStart=\"16dp\"",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(file.text, PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Use paddingStart/End for RTL support")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("android:padding(Left|Right)=")
    }
}

/**
 * All layout (XML) rules in this file.
 */
public fun layoutXmlRules(): List<ExpansionRule> = listOf(
    LayoutMissingWidthRule(),
    LayoutMissingHeightRule(),
    LayoutAbsoluteLayoutRule(),
    LayoutRelativeLayoutRule(),
    LayoutWeightWithoutZeroRule(),
    LayoutNestedWeightsRule(),
    LayoutDeepHierarchyRule(),
    LayoutScrollviewMatchParentChildRule(),
    LayoutNestedScrollviewRule(),
    LayoutHardcodedDpNotMultipleRule(),
    LayoutPixelDimensionRule(),
    LayoutNegativeMarginRule(),
    LayoutDuplicateIdRule(),
    LayoutIdNotSnakeRule(),
    LayoutConstraintMissingHorizontalRule(),
    LayoutConstraintMissingVerticalRule(),
    LayoutBiasOutOfRangeRule(),
    LayoutGuidelinePercentRangeRule(),
    LayoutIncludeNoIdRule(),
    LayoutMergeWithParamsRule(),
    LayoutViewstubNoInflatedIdRule(),
    LayoutSpaceViewRule(),
    LayoutElevationNoBackgroundRule(),
    LayoutRecyclerviewNoLayoutManagerRule(),
    LayoutOrientationMissingRule(),
    LayoutRootMatchParentItemRule(),
    LayoutHardcodedWidthLargeRule(),
    LayoutLeftRightMarginRule(),
    LayoutPaddingLeftRightRule(),
)
