package dev.rotalexdev.anything.preview.analysis.expansion

import dev.rotalexdev.anything.preview.analysis.AnalysisFile
import dev.rotalexdev.anything.preview.analysis.Severity

/*
 * resource naming rules. Each rule is a descriptor plus a lexical check;
 * spans point at the offending text and quick fixes are offered only when
 * the replacement is mechanical and safe.
 */

/**
 * Layout files read better prefixed by kind: activity_, fragment_, item_, dialog_.
 */
public class ResNameLayoutPrefixRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "res-name-layout-prefix",
        code = "RES_NAME_LAYOUT_PREFIX",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.RESOURCES,
        title = "Layout name prefix",
        description = "Layout files read better prefixed by kind: activity_, fragment_, item_, dialog_.",
        rationale = "Resource defects break localization, theming or build-time shrinking " +
            "and are cheap to fix at the source.",
        badExample = "main_screen.xml",
        goodExample = "activity_main.xml",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        if ("/res/layout" !in file.path) return
        val name = file.path.substringAfterLast('/').removeSuffix(".xml")
        val prefixes = listOf(
            "activity_",
            "fragment_",
            "item_",
            "dialog_",
            "view_",
            "layout_",
            "bottom_sheet_",
            "include_",
        )
        if (prefixes.none { name.startsWith(it) }) {
            context.reportFile(
                descriptor,
                "Layout $name lacks a kind prefix (activity_/fragment_/item_/...)",
            )
        }
    }
}

/**
 * View ids are snake_case.
 */
public class ResNameIdSnakeRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "res-name-id-snake",
        code = "RES_NAME_ID_SNAKE",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.RESOURCES,
        title = "Id not snake_case",
        description = "View ids are snake_case.",
        rationale = "Resource defects break localization, theming or build-time shrinking " +
            "and are cheap to fix at the source.",
        badExample = "@+id/userName",
        goodExample = "@+id/user_name",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Id " + match.group(1) + " should be snake_case")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("@\\+id/([A-Za-z]*[A-Z][A-Za-z0-9_]*)")
    }
}

/**
 * Ids prefixed by widget kind scan faster: btn_, tv_, iv_, et_.
 */
public class ResNameIdPrefixRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "res-name-id-prefix",
        code = "RES_NAME_ID_PREFIX",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.RESOURCES,
        title = "Id kind prefix",
        description = "Ids prefixed by widget kind scan faster: btn_, tv_, iv_, et_.",
        rationale = "Resource defects break localization, theming or build-time shrinking " +
            "and are cheap to fix at the source.",
        badExample = "@+id/submit",
        goodExample = "@+id/btn_submit",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val matches = TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)
        if (matches.size <= 8) return
        val first = matches.first()
        context.report(
            descriptor,
            first.span(file),
            "Many ids without kind prefix (" + matches.size + " occurrences, limit 8)",
        )
    }

    private companion object {
        val PATTERN: Regex = Regex("@\\+id/(?!btn_|tv_|iv_|et_|rv_|cb_|rb_|sw_|pb_|fab_|toolbar|root|container)[a-z_]+")
    }
}

/**
 * String resource names are snake_case.
 */
public class ResNameStringSnakeRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "res-name-string-snake",
        code = "RES_NAME_STRING_SNAKE",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.RESOURCES,
        title = "String name not snake_case",
        description = "String resource names are snake_case.",
        rationale = "Resource defects break localization, theming or build-time shrinking " +
            "and are cheap to fix at the source.",
        badExample = "<string name=\"appTitle\">",
        goodExample = "<string name=\"app_title\">",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "String " + match.group(1) + " should be snake_case")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("<string\\s+name=\\\"([A-Za-z]*[A-Z][A-Za-z0-9_]*)\\\"")
    }
}

/**
 * Colors named by role (primary, surface) survive rebrands; hue names do not.
 */
public class ResNameColorPrefixRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "res-name-color-prefix",
        code = "RES_NAME_COLOR_PREFIX",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.RESOURCES,
        title = "Color name semantics",
        description = "Colors named by role (primary, surface) survive rebrands; hue names do not.",
        rationale = "Resource defects break localization, theming or build-time shrinking " +
            "and are cheap to fix at the source.",
        badExample = "<color name=\"blue_500\">",
        goodExample = "<color name=\"primary\">",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Color " + match.group(1) + " named by hue, not role")
        }
    }

    private companion object {
        val PATTERN: Regex =
            Regex("<color\\s+name=\\\"(red|blue|green|yellow|orange|purple|pink|brown|gray|grey|black|white)_\\d+\\\"")
    }
}

/**
 * Dimen names should not embed the unit; the value carries it.
 */
public class ResNameDimenSuffixRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "res-name-dimen-suffix",
        code = "RES_NAME_DIMEN_SUFFIX",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.RESOURCES,
        title = "Dimen name unit",
        description = "Dimen names should not embed the unit; the value carries it.",
        rationale = "Resource defects break localization, theming or build-time shrinking " +
            "and are cheap to fix at the source.",
        badExample = "<dimen name=\"padding_16dp\">",
        goodExample = "<dimen name=\"padding_medium\">",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Dimen name embeds its unit")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("<dimen\\s+name=\\\"[a-z0-9_]*(dp|sp|px)\\\"")
    }
}

/**
 * Style names are PascalCase, optionally dotted.
 */
public class ResNameStylePascalRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "res-name-style-pascal",
        code = "RES_NAME_STYLE_PASCAL",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.RESOURCES,
        title = "Style name PascalCase",
        description = "Style names are PascalCase, optionally dotted.",
        rationale = "Resource defects break localization, theming or build-time shrinking " +
            "and are cheap to fix at the source.",
        badExample = "<style name=\"app_theme\">",
        goodExample = "<style name=\"AppTheme\">",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Style " + match.group(1) + " should be PascalCase")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("<style\\s+name=\\\"([a-z][A-Za-z0-9_.]*)\\\"")
    }
}

/**
 * Drawables prefixed by kind: ic_, bg_, selector_, divider_.
 */
public class ResNameDrawablePrefixRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "res-name-drawable-prefix",
        code = "RES_NAME_DRAWABLE_PREFIX",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.RESOURCES,
        title = "Drawable name prefix",
        description = "Drawables prefixed by kind: ic_, bg_, selector_, divider_.",
        rationale = "Resource defects break localization, theming or build-time shrinking " +
            "and are cheap to fix at the source.",
        badExample = "arrow_back.xml in drawable",
        goodExample = "ic_arrow_back.xml",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        if ("/res/drawable" !in file.path) return
        val name = file.path.substringAfterLast('/').substringBefore('.')
        val prefixes = listOf(
            "ic_", "bg_", "selector_", "divider_",
            "shape_", "ripple_", "layer_", "anim_", "transition_",
        )
        if (prefixes.none { name.startsWith(it) }) {
            context.reportFile(
                descriptor,
                "Drawable $name lacks a kind prefix (ic_/bg_/selector_/...)",
            )
        }
    }
}

/**
 * Menu files prefixed menu_ or named by host.
 */
public class ResNameMenuPrefixRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "res-name-menu-prefix",
        code = "RES_NAME_MENU_PREFIX",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.RESOURCES,
        title = "Menu name prefix",
        description = "Menu files prefixed menu_ or named by host.",
        rationale = "Resource defects break localization, theming or build-time shrinking " +
            "and are cheap to fix at the source.",
        badExample = "main.xml in menu",
        goodExample = "menu_main.xml",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        if ("/res/menu" !in file.path) return
        val name = file.path.substringAfterLast('/').removeSuffix(".xml")
        if (!name.startsWith("menu_")) {
            context.reportFile(descriptor, "Menu $name should start with menu_")
        }
    }
}

/**
 * Animation names state direction: slide_in_left, fade_out.
 */
public class ResNameAnimPrefixRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "res-name-anim-prefix",
        code = "RES_NAME_ANIM_PREFIX",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.RESOURCES,
        title = "Animation name direction",
        description = "Animation names state direction: slide_in_left, fade_out.",
        rationale = "Resource defects break localization, theming or build-time shrinking " +
            "and are cheap to fix at the source.",
        badExample = "anim1.xml",
        goodExample = "slide_in_left.xml",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        if ("/res/anim" !in file.path) return
        val name = file.path.substringAfterLast('/').removeSuffix(".xml")
        val hints = listOf(
            "in", "out", "enter", "exit", "fade", "slide",
            "scale", "rotate", "bounce", "pulse",
        )
        if (hints.none { it in name }) {
            context.reportFile(
                descriptor,
                "Animation $name does not describe its motion",
            )
        }
    }
}

/**
 * Plurals resources read as counts: items_count, days_remaining.
 */
public class ResNamePluralSuffixRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "res-name-plural-suffix",
        code = "RES_NAME_PLURAL_SUFFIX",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.RESOURCES,
        title = "Plurals name",
        description = "Plurals resources read as counts: items_count, days_remaining.",
        rationale = "Resource defects break localization, theming or build-time shrinking " +
            "and are cheap to fix at the source.",
        badExample = "<plurals name=\"item\">",
        goodExample = "<plurals name=\"items_count\">",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Plurals " + match.group(1) + " should read as a count")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("<plurals\\s+name=\\\"([a-z]+)\\\"")
    }
}

/**
 * Array resources use plural names.
 */
public class ResNameArraySuffixRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "res-name-array-suffix",
        code = "RES_NAME_ARRAY_SUFFIX",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.RESOURCES,
        title = "Array name plural",
        description = "Array resources use plural names.",
        rationale = "Resource defects break localization, theming or build-time shrinking " +
            "and are cheap to fix at the source.",
        badExample = "<string-array name=\"option\">",
        goodExample = "<string-array name=\"options\">",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val pattern = Regex("""<string-array\s+name="([a-z_]+)"""")
        for (match in pattern.findAll(file.text)) {
            context.checkCancelled()
            val name = match.groupValues[1]
            if (!name.endsWith("s")) {
                context.report(
                    descriptor,
                    file.span(match.range.first, match.range.last + 1),
                    "Array $name should be plural",
                )
            }
        }
    }
}

/**
 * Boolean resources read as predicates: is_, has_, show_.
 */
public class ResNameBoolPrefixRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "res-name-bool-prefix",
        code = "RES_NAME_BOOL_PREFIX",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.RESOURCES,
        title = "Bool name prefix",
        description = "Boolean resources read as predicates: is_, has_, show_.",
        rationale = "Resource defects break localization, theming or build-time shrinking " +
            "and are cheap to fix at the source.",
        badExample = "<bool name=\"tablet\">",
        goodExample = "<bool name=\"is_tablet\">",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Bool " + match.group(1) + " should be a predicate")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("<bool\\s+name=\\\"(?!is_|has_|show_|enable_|allow_)([a-z_]+)\\\"")
    }
}

/**
 * Integer resources say what they count: max_retries, grid_columns.
 */
public class ResNameIntegerSuffixRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "res-name-integer-suffix",
        code = "RES_NAME_INTEGER_SUFFIX",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.RESOURCES,
        title = "Integer name clarity",
        description = "Integer resources say what they count: max_retries, grid_columns.",
        rationale = "Resource defects break localization, theming or build-time shrinking " +
            "and are cheap to fix at the source.",
        badExample = "<integer name=\"count\">",
        goodExample = "<integer name=\"max_retries\">",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Integer " + match.group(1) + " is vague")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("<integer\\s+name=\\\"(count|num|value|size|amount)\\\"")
    }
}

/**
 * Custom attributes are camelCase.
 */
public class ResNameAttrCamelRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "res-name-attr-camel",
        code = "RES_NAME_ATTR_CAMEL",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.RESOURCES,
        title = "Attr name camelCase",
        description = "Custom attributes are camelCase.",
        rationale = "Resource defects break localization, theming or build-time shrinking " +
            "and are cheap to fix at the source.",
        badExample = "<attr name=\"my_color\"",
        goodExample = "<attr name=\"myColor\"",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Attr " + match.group(1) + " should be camelCase")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("<attr\\s+name=\\\"([a-z]+_[a-z_]+)\\\"")
    }
}

/**
 * Font resource names are snake_case.
 */
public class ResNameFontSnakeRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "res-name-font-snake",
        code = "RES_NAME_FONT_SNAKE",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.RESOURCES,
        title = "Font name snake_case",
        description = "Font resource names are snake_case.",
        rationale = "Resource defects break localization, theming or build-time shrinking " +
            "and are cheap to fix at the source.",
        badExample = "Roboto-Bold.ttf in font",
        goodExample = "roboto_bold.xml",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        if ("/res/font" !in file.path) return
        val name = file.path.substringAfterLast('/').substringBefore('.')
        if (name != name.lowercase() || "-" in name) {
            context.reportFile(
                descriptor,
                "Font $name should be snake_case",
            )
        }
    }
}

/**
 * Raw resource names are snake_case without dashes.
 */
public class ResNameRawSnakeRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "res-name-raw-snake",
        code = "RES_NAME_RAW_SNAKE",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.RESOURCES,
        title = "Raw name snake_case",
        description = "Raw resource names are snake_case without dashes.",
        rationale = "Resource defects break localization, theming or build-time shrinking " +
            "and are cheap to fix at the source.",
        badExample = "intro-video.mp4 in raw",
        goodExample = "intro_video.mp4",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        if ("/res/raw" !in file.path) return
        val name = file.path.substringAfterLast('/').substringBefore('.')
        if (name != name.lowercase() || "-" in name) {
            context.reportFile(descriptor, "Raw $name should be snake_case")
        }
    }
}

/**
 * Navigation graphs named by flow: nav_main, checkout_graph.
 */
public class ResNameNavGraphRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "res-name-nav-graph",
        code = "RES_NAME_NAV_GRAPH",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.RESOURCES,
        title = "Navigation graph name",
        description = "Navigation graphs named by flow: nav_main, checkout_graph.",
        rationale = "Resource defects break localization, theming or build-time shrinking " +
            "and are cheap to fix at the source.",
        badExample = "graph.xml in navigation",
        goodExample = "nav_main.xml",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        if ("/res/navigation" !in file.path) return
        val name = file.path.substringAfterLast('/').removeSuffix(".xml")
        if (!name.startsWith("nav_") && !name.endsWith("_graph")) {
            context.reportFile(
                descriptor,
                "Navigation graph $name should be nav_* or *_graph",
            )
        }
    }
}

/**
 * Launcher icons are ic_launcher by convention.
 */
public class ResNameMipmapIconRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "res-name-mipmap-icon",
        code = "RES_NAME_MIPMAP_ICON",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.RESOURCES,
        title = "Mipmap icon name",
        description = "Launcher icons are ic_launcher by convention.",
        rationale = "Resource defects break localization, theming or build-time shrinking " +
            "and are cheap to fix at the source.",
        badExample = "icon.png in mipmap",
        goodExample = "ic_launcher.png",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        if ("/res/mipmap" !in file.path) return
        val name = file.path.substringAfterLast('/').substringBefore('.')
        if (!name.startsWith("ic_launcher")) {
            context.reportFile(
                descriptor,
                "Mipmap $name is not ic_launcher*",
            )
        }
    }
}

/**
 * Values files are named by type: strings, colors, dimens, themes.
 */
public class ResNameValuesFileRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "res-name-values-file",
        code = "RES_NAME_VALUES_FILE",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.RESOURCES,
        title = "Values file name",
        description = "Values files are named by type: strings, colors, dimens, themes.",
        rationale = "Resource defects break localization, theming or build-time shrinking " +
            "and are cheap to fix at the source.",
        badExample = "misc.xml in values",
        goodExample = "split by type",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        if ("/res/values" !in file.path) return
        val name = file.path.substringAfterLast('/').removeSuffix(".xml")
        val known = setOf(
            "strings", "colors", "dimens", "themes",
            "styles", "attrs", "ids", "arrays", "bools", "integers",
            "plurals", "fonts", "drawables",
        )
        if (name !in known &&
            !name.startsWith("themes") &&
            !name.startsWith("styles")
        ) {
            context.reportFile(
                descriptor,
                "Values file $name is not a standard type file",
            )
        }
    }
}

/**
 * Same id declared twice in one layout is usually a copy-paste error.
 */
public class ResNameIdDuplicateFileRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "res-name-id-duplicate-file",
        code = "RES_NAME_ID_DUPLICATE_FILE",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.RESOURCES,
        title = "Id repeated in file",
        description = "Same id declared twice in one layout is usually a copy-paste error.",
        rationale = "Resource defects break localization, theming or build-time shrinking " +
            "and are cheap to fix at the source.",
        badExample = "two @+id/title",
        goodExample = "unique ids",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val ids = XmlScanner.declaredIds(file.text).map { it.first }
        val duplicates = ids.groupingBy { it }.eachCount()
            .filterValues { it > 1 }.keys
        for (id in duplicates) {
            context.checkCancelled()
            context.reportFile(descriptor, "Id $id declared more than once")
        }
    }
}

/**
 * Strings prefixed by feature group translations: login_title, home_empty.
 */
public class ResNameStringPrefixFeatureRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "res-name-string-prefix-feature",
        code = "RES_NAME_STRING_PREFIX_FEATURE",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.RESOURCES,
        title = "String feature prefix",
        description = "Strings prefixed by feature group translations: login_title, home_empty.",
        rationale = "Resource defects break localization, theming or build-time shrinking " +
            "and are cheap to fix at the source.",
        badExample = "<string name=\"title\">",
        goodExample = "<string name=\"login_title\">",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val matches = TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)
        if (matches.size <= 3) return
        val first = matches.first()
        context.report(
            descriptor,
            first.span(file),
            "Generic string names; prefix by feature (" + matches.size + " occurrences, limit 3)",
        )
    }

    private companion object {
        val PATTERN: Regex = Regex("<string\\s+name=\\\"(title|subtitle|description|label|hint|error|message)\\\"")
    }
}

/**
 * Themes named Theme.App or AppTheme consistently.
 */
public class ResNameThemePrefixRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "res-name-theme-prefix",
        code = "RES_NAME_THEME_PREFIX",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.RESOURCES,
        title = "Theme name prefix",
        description = "Themes named Theme.App or AppTheme consistently.",
        rationale = "Resource defects break localization, theming or build-time shrinking " +
            "and are cheap to fix at the source.",
        badExample = "<style name=\"MyTheme\">",
        goodExample = "<style name=\"Theme.MyApp\">",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val pattern = Regex("""<style\s+name="([^"]+)"[^>]*parent="[^"]*[Tt]heme""")
        for (match in pattern.findAll(file.text)) {
            context.checkCancelled()
            val name = match.groupValues[1]
            if (!name.startsWith("Theme") && !name.endsWith("Theme")) {
                context.report(
                    descriptor,
                    file.span(match.range.first, match.range.last + 1),
                    "Theme style $name should start or end with Theme",
                )
            }
        }
    }
}

/**
 * State drawables named by state: btn_primary_pressed, tab_selected.
 */
public class ResNameSelectorStateRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "res-name-selector-state",
        code = "RES_NAME_SELECTOR_STATE",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.RESOURCES,
        title = "Selector state in name",
        description = "State drawables named by state: btn_primary_pressed, tab_selected.",
        rationale = "Resource defects break localization, theming or build-time shrinking " +
            "and are cheap to fix at the source.",
        badExample = "button2.xml selector",
        goodExample = "btn_primary_pressed.xml",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        if ("<selector" !in file.text) return
        val name = file.path.substringAfterLast('/').substringBefore('.')
        val states = listOf(
            "pressed",
            "selected",
            "checked",
            "disabled",
            "focused",
            "activated",
            "state",
        )
        if (states.none { it in name } && !name.startsWith("selector_")) {
            context.reportFile(
                descriptor,
                "Selector $name does not name its state",
            )
        }
    }
}

/**
 * All resource naming rules in this file.
 */
public fun resourceNamingRules(): List<ExpansionRule> = listOf(
    ResNameLayoutPrefixRule(),
    ResNameIdSnakeRule(),
    ResNameIdPrefixRule(),
    ResNameStringSnakeRule(),
    ResNameColorPrefixRule(),
    ResNameDimenSuffixRule(),
    ResNameStylePascalRule(),
    ResNameDrawablePrefixRule(),
    ResNameMenuPrefixRule(),
    ResNameAnimPrefixRule(),
    ResNamePluralSuffixRule(),
    ResNameArraySuffixRule(),
    ResNameBoolPrefixRule(),
    ResNameIntegerSuffixRule(),
    ResNameAttrCamelRule(),
    ResNameFontSnakeRule(),
    ResNameRawSnakeRule(),
    ResNameNavGraphRule(),
    ResNameMipmapIconRule(),
    ResNameValuesFileRule(),
    ResNameIdDuplicateFileRule(),
    ResNameStringPrefixFeatureRule(),
    ResNameThemePrefixRule(),
    ResNameSelectorStateRule(),
)
