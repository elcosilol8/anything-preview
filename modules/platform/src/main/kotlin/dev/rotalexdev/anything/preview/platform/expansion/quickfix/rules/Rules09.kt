package dev.rotalexdev.anything.preview.platform.expansion.quickfix.rules

import dev.rotalexdev.anything.preview.platform.QuickFixKind
import dev.rotalexdev.anything.preview.platform.Severity
import dev.rotalexdev.anything.preview.platform.expansion.quickfix.core.RuleCategory
import dev.rotalexdev.anything.preview.platform.expansion.quickfix.core.RuleCondition
import dev.rotalexdev.anything.preview.platform.expansion.quickfix.core.RuleExample
import dev.rotalexdev.anything.preview.platform.expansion.quickfix.core.RuleIdentity
import dev.rotalexdev.anything.preview.platform.expansion.quickfix.core.RuleMatch
import dev.rotalexdev.anything.preview.platform.expansion.quickfix.core.RuleSafety
import dev.rotalexdev.anything.preview.platform.expansion.quickfix.core.RuleSpec
import dev.rotalexdev.anything.preview.platform.expansion.quickfix.core.RuleTransform
import dev.rotalexdev.anything.preview.platform.expansion.quickfix.core.SafetyLevel
import dev.rotalexdev.anything.preview.platform.expansion.quickfix.core.TransformKind

/** Add leading zero to fractional values. */
public val cssLeadingZeroRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "css.leading-zero",
        title = "Add leading zero to fractional values",
        category = RuleCategory.HTML_CSS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "css.leading-zero",
        tags = listOf("css", "numbers"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.css", "**/*.scss"),
        pattern = ":\\s*\\.(\\d+)(em|rem|s|ms)\\b",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = ": 0.\u00241\u00242",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Leading zeros are easier to scan.",
    ),
    example = RuleExample(
        fileName = "styles.css",
        beforeLines = listOf("transition: .5s;"),
        afterLines = listOf("transition: 0.5s;"),
    ),
)

/** Remove !important. */
public val cssImportantRemovalRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "css.important-removal",
        title = "Remove !important",
        category = RuleCategory.HTML_CSS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "css.important-removal",
        tags = listOf("css", "specificity"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.css", "**/*.scss"),
        pattern = "\\s*!important",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.RISKY,
        priority = 20,
        idempotent = true,
        explanation = "!important breaks the cascade; fix specificity instead.",
    ),
    example = RuleExample(
        fileName = "styles.css",
        beforeLines = listOf("color: red !important;"),
        afterLines = listOf("color: red;"),
    ),
)

/** Shorten hex colors. */
public val cssHexShorthandRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "css.hex-shorthand",
        title = "Shorten hex colors",
        category = RuleCategory.HTML_CSS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "css.hex-shorthand",
        tags = listOf("css", "colors"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.css", "**/*.scss"),
        pattern = "#([0-9a-f])\\1([0-9a-f])\\2([0-9a-f])\\3\\b",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "#\u00241\u00242\u00243",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Doubled hex digits can be written once.",
    ),
    example = RuleExample(
        fileName = "styles.css",
        beforeLines = listOf("color: #aabbcc;"),
        afterLines = listOf("color: #abc;"),
    ),
)

/** Flag rgb() colors. */
public val cssRgbToHexHintRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "css.rgb-to-hex-hint",
        title = "Flag rgb() colors",
        category = RuleCategory.HTML_CSS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "css.rgb-to-hex-hint",
        tags = listOf("css", "colors"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.css", "**/*.scss"),
        pattern = "rgb\\((\\d+),\\s*(\\d+),\\s*(\\d+)\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "rgb(\u00241 \u00242 \u00243)",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Modern rgb() uses space-separated channels.",
    ),
    example = RuleExample(
        fileName = "styles.css",
        beforeLines = listOf("color: rgb(17, 34, 51);"),
        afterLines = listOf("color: rgb(17 34 51);"),
    ),
)

/** Collapse margin longhands hint. */
public val cssMarginShorthandRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "css.margin-shorthand",
        title = "Collapse margin longhands hint",
        category = RuleCategory.HTML_CSS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "css.margin-shorthand",
        tags = listOf("css", "shorthand"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.css", "**/*.scss"),
        pattern = "margin-top:\\s*(\\d+)px;\\s*margin-right:\\s*\\1px;" +
            "\\s*margin-bottom:\\s*\\1px;\\s*margin-left:\\s*\\1px;",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "margin: \u00241px;",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "One shorthand replaces four longhands.",
    ),
    example = RuleExample(
        fileName = "styles.css",
        beforeLines = listOf("margin-top: 8px; margin-right: 8px; margin-bottom: 8px; margin-left: 8px;"),
        afterLines = listOf("margin: 8px;"),
    ),
)

/** Collapse padding longhands hint. */
public val cssPaddingShorthandRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "css.padding-shorthand",
        title = "Collapse padding longhands hint",
        category = RuleCategory.HTML_CSS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "css.padding-shorthand",
        tags = listOf("css", "shorthand"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.css", "**/*.scss"),
        pattern = "padding-top:\\s*(\\d+)px;\\s*padding-right:\\s*\\1px;" +
            "\\s*padding-bottom:\\s*\\1px;\\s*padding-left:\\s*\\1px;",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "padding: \u00241px;",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "One shorthand replaces four longhands.",
    ),
    example = RuleExample(
        fileName = "styles.css",
        beforeLines = listOf("padding-top: 8px; padding-right: 8px; padding-bottom: 8px; padding-left: 8px;"),
        afterLines = listOf("padding: 8px;"),
    ),
)

/** Use numeric font-weight. */
public val cssFontWeightBoldRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "css.font-weight-bold",
        title = "Use numeric font-weight",
        category = RuleCategory.HTML_CSS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "css.font-weight-bold",
        tags = listOf("css", "typography"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.css", "**/*.scss"),
        pattern = "font-weight:\\s*bold\\b",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "font-weight: 700",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Numeric weights map to variable font axes.",
    ),
    example = RuleExample(
        fileName = "styles.css",
        beforeLines = listOf("font-weight: bold;"),
        afterLines = listOf("font-weight: 700;"),
    ),
)

/** Use numeric font-weight 400. */
public val cssFontWeightNormalRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "css.font-weight-normal",
        title = "Use numeric font-weight 400",
        category = RuleCategory.HTML_CSS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "css.font-weight-normal",
        tags = listOf("css", "typography"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.css", "**/*.scss"),
        pattern = "font-weight:\\s*normal\\b",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "font-weight: 400",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Numeric weights map to variable font axes.",
    ),
    example = RuleExample(
        fileName = "styles.css",
        beforeLines = listOf("font-weight: normal;"),
        afterLines = listOf("font-weight: 400;"),
    ),
)

/** Replace float layout with flex hint. */
public val cssDisplayBlockFlexRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "css.display-block-flex",
        title = "Replace float layout with flex hint",
        category = RuleCategory.HTML_CSS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "css.display-block-flex",
        tags = listOf("css", "layout"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.css", "**/*.scss"),
        pattern = "float:\\s*left\\b",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "display: flex /* was float: left */",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.RISKY,
        priority = 20,
        idempotent = false,
        explanation = "Flexbox replaces float layouts.",
    ),
    example = RuleExample(
        fileName = "styles.css",
        beforeLines = listOf("float: left;"),
        afterLines = listOf("display: flex /* was float: left */;"),
    ),
)

/** Center with inset shorthand. */
public val cssPositionAbsoluteCenterRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "css.position-absolute-center",
        title = "Center with inset shorthand",
        category = RuleCategory.HTML_CSS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "css.position-absolute-center",
        tags = listOf("css", "shorthand"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.css", "**/*.scss"),
        pattern = "top:\\s*0;\\s*right:\\s*0;\\s*bottom:\\s*0;\\s*left:\\s*0;",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "inset: 0;",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "inset is shorthand for the four offsets.",
    ),
    example = RuleExample(
        fileName = "styles.css",
        beforeLines = listOf("top: 0; right: 0; bottom: 0; left: 0;"),
        afterLines = listOf("inset: 0;"),
    ),
)

/** Use border 0 instead of none. */
public val cssBorderNoneRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "css.border-none",
        title = "Use border 0 instead of none",
        category = RuleCategory.HTML_CSS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "css.border-none",
        tags = listOf("css", "borders"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.css", "**/*.scss"),
        pattern = "border:\\s*none\\b",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "border: 0",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "border: 0 also resets the width.",
    ),
    example = RuleExample(
        fileName = "styles.css",
        beforeLines = listOf("border: none;"),
        afterLines = listOf("border: 0;"),
    ),
)

/** Flag outline none. */
public val cssOutlineNoneRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "css.outline-none",
        title = "Flag outline none",
        category = RuleCategory.ACCESSIBILITY,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "css.outline-none",
        tags = listOf("css", "accessibility"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.css", "**/*.scss"),
        pattern = "outline:\\s*none\\b",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "outline: 2px solid currentColor",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Removing outlines hides keyboard focus.",
    ),
    example = RuleExample(
        fileName = "styles.css",
        beforeLines = listOf("outline: none;"),
        afterLines = listOf("outline: 2px solid currentColor;"),
    ),
)

/** Avoid transition all. */
public val cssTransitionAllRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "css.transition-all",
        title = "Avoid transition all",
        category = RuleCategory.PERFORMANCE,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "css.transition-all",
        tags = listOf("css", "performance"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.css", "**/*.scss"),
        pattern = "transition:\\s*all\\b",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "transition: opacity, transform",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Transitioning all properties animates layout accidentally.",
    ),
    example = RuleExample(
        fileName = "styles.css",
        beforeLines = listOf("transition: all 200ms;"),
        afterLines = listOf("transition: opacity, transform 200ms;"),
    ),
)

/** Flag will-change overuse. */
public val cssWillChangeRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "css.will-change",
        title = "Flag will-change overuse",
        category = RuleCategory.PERFORMANCE,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "css.will-change",
        tags = listOf("css", "performance"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.css", "**/*.scss"),
        pattern = "will-change:\\s*(\\w+);",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "/* will-change: \u00241 removed */",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "will-change allocates layers; use it sparingly.",
    ),
    example = RuleExample(
        fileName = "styles.css",
        beforeLines = listOf("will-change: transform;"),
        afterLines = listOf("/* will-change: transform removed */"),
    ),
)

/** Replace ID selectors with classes hint. */
public val cssIdSelectorRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "css.id-selector",
        title = "Replace ID selectors with classes hint",
        category = RuleCategory.HTML_CSS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "css.id-selector",
        tags = listOf("css", "specificity"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.css", "**/*.scss"),
        pattern = "^#(\\w+)\\s*\\{",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = ".\u00241 {",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "ID selectors have excessive specificity.",
    ),
    example = RuleExample(
        fileName = "styles.css",
        beforeLines = listOf("#header { color: red; }"),
        afterLines = listOf(".header { color: red; }"),
    ),
)

/** Flag universal selector. */
public val cssUniversalSelectorRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "css.universal-selector",
        title = "Flag universal selector",
        category = RuleCategory.PERFORMANCE,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "css.universal-selector",
        tags = listOf("css", "performance"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.css", "**/*.scss"),
        pattern = "^\\*\\s*\\{",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "html {",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.RISKY,
        priority = 20,
        idempotent = true,
        explanation = "Universal selectors match every element.",
    ),
    example = RuleExample(
        fileName = "styles.css",
        beforeLines = listOf("* { margin: 0; }"),
        afterLines = listOf("html { margin: 0; }"),
    ),
)

/** Cap z-index values. */
public val cssZIndexHugeRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "css.z-index-huge",
        title = "Cap z-index values",
        category = RuleCategory.HTML_CSS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "css.z-index-huge",
        tags = listOf("css", "stacking"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.css", "**/*.scss"),
        pattern = "z-index:\\s*\\d{5,}\\b",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "z-index: 100",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Huge z-index values signal a stacking arms race.",
    ),
    example = RuleExample(
        fileName = "styles.css",
        beforeLines = listOf("z-index: 99999;"),
        afterLines = listOf("z-index: 100;"),
    ),
)

/** Use unitless line-height. */
public val cssLineHeightUnitRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "css.line-height-unit",
        title = "Use unitless line-height",
        category = RuleCategory.HTML_CSS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "css.line-height-unit",
        tags = listOf("css", "typography"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.css", "**/*.scss"),
        pattern = "line-height:\\s*(\\d+)px\\b",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "line-height: 1.5",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Unitless line-height scales with font size.",
    ),
    example = RuleExample(
        fileName = "styles.css",
        beforeLines = listOf("line-height: 24px;"),
        afterLines = listOf("line-height: 1.5;"),
    ),
)

/** Use rem for font-size. */
public val cssFontSizePxRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "css.font-size-px",
        title = "Use rem for font-size",
        category = RuleCategory.ACCESSIBILITY,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "css.font-size-px",
        tags = listOf("css", "typography", "accessibility"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.css", "**/*.scss"),
        pattern = "font-size:\\s*16px\\b",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "font-size: 1rem",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "rem respects the user root font size.",
    ),
    example = RuleExample(
        fileName = "styles.css",
        beforeLines = listOf("font-size: 16px;"),
        afterLines = listOf("font-size: 1rem;"),
    ),
)

/** Remove -webkit- prefix from border-radius. */
public val cssVendorPrefixBorderRadiusRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "css.vendor-prefix-border-radius",
        title = "Remove -webkit- prefix from border-radius",
        category = RuleCategory.HTML_CSS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "css.vendor-prefix-border-radius",
        tags = listOf("css", "vendor-prefix"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.css", "**/*.scss"),
        pattern = "-webkit-border-radius\\s*:",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "border-radius:",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Modern browsers support border-radius unprefixed.",
    ),
    example = RuleExample(
        fileName = "styles.css",
        beforeLines = listOf("-webkit-border-radius: value;"),
        afterLines = listOf("border-radius: value;"),
    ),
)

/** Remove -moz- prefix from border-radius. */
public val cssVendorPrefixMozBorderRadiusRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "css.vendor-prefix-moz-border-radius",
        title = "Remove -moz- prefix from border-radius",
        category = RuleCategory.HTML_CSS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "css.vendor-prefix-moz-border-radius",
        tags = listOf("css", "vendor-prefix"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.css", "**/*.scss"),
        pattern = "-moz-border-radius\\s*:",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "border-radius:",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Modern browsers support border-radius unprefixed.",
    ),
    example = RuleExample(
        fileName = "styles.css",
        beforeLines = listOf("-moz-border-radius: value;"),
        afterLines = listOf("border-radius: value;"),
    ),
)

/** Remove -webkit- prefix from box-shadow. */
public val cssVendorPrefixBoxShadowRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "css.vendor-prefix-box-shadow",
        title = "Remove -webkit- prefix from box-shadow",
        category = RuleCategory.HTML_CSS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "css.vendor-prefix-box-shadow",
        tags = listOf("css", "vendor-prefix"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.css", "**/*.scss"),
        pattern = "-webkit-box-shadow\\s*:",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "box-shadow:",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Modern browsers support box-shadow unprefixed.",
    ),
    example = RuleExample(
        fileName = "styles.css",
        beforeLines = listOf("-webkit-box-shadow: value;"),
        afterLines = listOf("box-shadow: value;"),
    ),
)

/** Remove -moz- prefix from box-shadow. */
public val cssVendorPrefixMozBoxShadowRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "css.vendor-prefix-moz-box-shadow",
        title = "Remove -moz- prefix from box-shadow",
        category = RuleCategory.HTML_CSS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "css.vendor-prefix-moz-box-shadow",
        tags = listOf("css", "vendor-prefix"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.css", "**/*.scss"),
        pattern = "-moz-box-shadow\\s*:",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "box-shadow:",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Modern browsers support box-shadow unprefixed.",
    ),
    example = RuleExample(
        fileName = "styles.css",
        beforeLines = listOf("-moz-box-shadow: value;"),
        afterLines = listOf("box-shadow: value;"),
    ),
)

/** Remove -webkit- prefix from transform. */
public val cssVendorPrefixTransformRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "css.vendor-prefix-transform",
        title = "Remove -webkit- prefix from transform",
        category = RuleCategory.HTML_CSS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "css.vendor-prefix-transform",
        tags = listOf("css", "vendor-prefix"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.css", "**/*.scss"),
        pattern = "-webkit-transform\\s*:",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "transform:",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Modern browsers support transform unprefixed.",
    ),
    example = RuleExample(
        fileName = "styles.css",
        beforeLines = listOf("-webkit-transform: value;"),
        afterLines = listOf("transform: value;"),
    ),
)

/** Remove -moz- prefix from transform. */
public val cssVendorPrefixMozTransformRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "css.vendor-prefix-moz-transform",
        title = "Remove -moz- prefix from transform",
        category = RuleCategory.HTML_CSS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "css.vendor-prefix-moz-transform",
        tags = listOf("css", "vendor-prefix"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.css", "**/*.scss"),
        pattern = "-moz-transform\\s*:",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "transform:",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Modern browsers support transform unprefixed.",
    ),
    example = RuleExample(
        fileName = "styles.css",
        beforeLines = listOf("-moz-transform: value;"),
        afterLines = listOf("transform: value;"),
    ),
)

/** Remove -webkit- prefix from transition. */
public val cssVendorPrefixTransitionRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "css.vendor-prefix-transition",
        title = "Remove -webkit- prefix from transition",
        category = RuleCategory.HTML_CSS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "css.vendor-prefix-transition",
        tags = listOf("css", "vendor-prefix"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.css", "**/*.scss"),
        pattern = "-webkit-transition\\s*:",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "transition:",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Modern browsers support transition unprefixed.",
    ),
    example = RuleExample(
        fileName = "styles.css",
        beforeLines = listOf("-webkit-transition: value;"),
        afterLines = listOf("transition: value;"),
    ),
)

/** Remove -moz- prefix from transition. */
public val cssVendorPrefixMozTransitionRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "css.vendor-prefix-moz-transition",
        title = "Remove -moz- prefix from transition",
        category = RuleCategory.HTML_CSS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "css.vendor-prefix-moz-transition",
        tags = listOf("css", "vendor-prefix"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.css", "**/*.scss"),
        pattern = "-moz-transition\\s*:",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "transition:",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Modern browsers support transition unprefixed.",
    ),
    example = RuleExample(
        fileName = "styles.css",
        beforeLines = listOf("-moz-transition: value;"),
        afterLines = listOf("transition: value;"),
    ),
)

/** Remove -webkit- prefix from animation. */
public val cssVendorPrefixAnimationRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "css.vendor-prefix-animation",
        title = "Remove -webkit- prefix from animation",
        category = RuleCategory.HTML_CSS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "css.vendor-prefix-animation",
        tags = listOf("css", "vendor-prefix"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.css", "**/*.scss"),
        pattern = "-webkit-animation\\s*:",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "animation:",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Modern browsers support animation unprefixed.",
    ),
    example = RuleExample(
        fileName = "styles.css",
        beforeLines = listOf("-webkit-animation: value;"),
        afterLines = listOf("animation: value;"),
    ),
)
