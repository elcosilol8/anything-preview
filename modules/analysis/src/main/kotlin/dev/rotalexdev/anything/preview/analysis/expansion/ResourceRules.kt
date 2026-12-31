package dev.rotalexdev.anything.preview.analysis.expansion

import dev.rotalexdev.anything.preview.analysis.AnalysisFile
import dev.rotalexdev.anything.preview.analysis.QuickFix
import dev.rotalexdev.anything.preview.analysis.Severity
import dev.rotalexdev.anything.preview.analysis.TextEdit

/*
 * resources rules. Each rule is a descriptor plus a lexical check;
 * spans point at the offending text and quick fixes are offered only when
 * the replacement is mechanical and safe.
 */

/**
 * android:text is a literal instead of @string, so it cannot be translated.
 */
public class ResHardcodedTextRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "res-hardcoded-text",
        code = "RES_HARDCODED_TEXT",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.RESOURCES,
        title = "Hardcoded android:text",
        description = "android:text is a literal instead of @string, so it cannot be translated.",
        rationale = "Resource defects break localization, theming or build-time shrinking " +
            "and are cheap to fix at the source.",
        badExample = "android:text=\"Hello\"",
        goodExample = "android:text=\"@string/hello\"",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (tag in XmlScanner.tags(file.text)) {
            context.checkCancelled()
            if (tag.isEndTag) continue
            val attribute = tag.attr("text") ?: continue
            if (!VALUE_PATTERN.matches(attribute.value)) continue
            val span = file.span(attribute.valueStart, attribute.valueEnd)
            context.report(descriptor, span, "Hardcoded text should be a @string resource")
        }
    }

    private companion object {
        val VALUE_PATTERN: Regex = Regex("(?!@|\\?|\\{\\{).+")
    }
}

/**
 * android:hint is a literal instead of @string.
 */
public class ResHardcodedHintRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "res-hardcoded-hint",
        code = "RES_HARDCODED_HINT",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.RESOURCES,
        title = "Hardcoded android:hint",
        description = "android:hint is a literal instead of @string.",
        rationale = "Resource defects break localization, theming or build-time shrinking " +
            "and are cheap to fix at the source.",
        badExample = "android:hint=\"Email\"",
        goodExample = "android:hint=\"@string/email_hint\"",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (tag in XmlScanner.tags(file.text)) {
            context.checkCancelled()
            if (tag.isEndTag) continue
            val attribute = tag.attr("hint") ?: continue
            if (!VALUE_PATTERN.matches(attribute.value)) continue
            val span = file.span(attribute.valueStart, attribute.valueEnd)
            context.report(descriptor, span, "Hardcoded hint should be a @string resource")
        }
    }

    private companion object {
        val VALUE_PATTERN: Regex = Regex("(?!@).+")
    }
}

/**
 * Color literal in layout instead of @color or theme attribute.
 */
public class ResHardcodedColorRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "res-hardcoded-color",
        code = "RES_HARDCODED_COLOR",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.RESOURCES,
        title = "Hardcoded color value",
        description = "Color literal in layout instead of @color or theme attribute.",
        rationale = "Resource defects break localization, theming or build-time shrinking " +
            "and are cheap to fix at the source.",
        badExample = "android:textColor=\"#FF0000\"",
        goodExample = "android:textColor=\"@color/error\"",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(file.text, PATTERN)) {
            context.checkCancelled()
            context.report(
                descriptor,
                match.span(file),
                "Hardcoded color " + match.value + "; use @color or a theme attribute",
            )
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\\"#[0-9A-Fa-f]{6,8}\\\"")
    }
}

/**
 * Dimension literal instead of @dimen; repeated values drift apart.
 */
public class ResHardcodedDimensionRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "res-hardcoded-dimension",
        code = "RES_HARDCODED_DIMENSION",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.RESOURCES,
        title = "Hardcoded dimension",
        description = "Dimension literal instead of @dimen; repeated values drift apart.",
        rationale = "Resource defects break localization, theming or build-time shrinking " +
            "and are cheap to fix at the source.",
        badExample = "android:padding=\"16dp\"",
        goodExample = "android:padding=\"@dimen/padding_medium\"",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val matches = TextSearch.findAll(file.text, PATTERN)
        if (matches.size <= 8) return
        val first = matches.first()
        context.report(
            descriptor,
            first.span(file),
            "Many hardcoded dp dimensions; extract @dimen values (" + matches.size + " occurrences, limit 8)",
        )
    }

    private companion object {
        val PATTERN: Regex = Regex("\\\"\\d+dp\\\"")
    }
}

/**
 * String resource names should be snake_case.
 */
public class ResStringNameNotSnakeRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "res-string-name-not-snake",
        code = "RES_STRING_NAME_NOT_SNAKE",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.RESOURCES,
        title = "String name not snake_case",
        description = "String resource names should be snake_case.",
        rationale = "Resource defects break localization, theming or build-time shrinking " +
            "and are cheap to fix at the source.",
        badExample = "<string name=\"appName\">",
        goodExample = "<string name=\"app_name\">",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(file.text, PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "String name " + match.group(1) + " should be snake_case")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("<string name=\\\"([A-Za-z]*[A-Z][A-Za-z0-9_]*)\\\"")
    }
}

/**
 * <plurals> without quantity=other crashes for most locales.
 */
public class ResPluralsMissingOtherRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "res-plurals-missing-other",
        code = "RES_PLURALS_MISSING_OTHER",
        severity = severityOverride ?: Severity.ERROR,
        category = RuleCategory.RESOURCES,
        title = "Plurals missing other",
        description = "<plurals> without quantity=other crashes for most locales.",
        rationale = "Resource defects break localization, theming or build-time shrinking " +
            "and are cheap to fix at the source.",
        badExample = "<plurals><item quantity=\"one\">",
        goodExample = "add <item quantity=\"other\">",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        if ("<plurals" !in file.text) return
        if ("quantity=\"other\"" in file.text) return
        context.reportFile(descriptor, "<plurals> is missing quantity=\"other\"")
    }
}

/**
 * String mixes positional %1$s and non-positional %s format specifiers.
 */
public class ResStringFormatMixedRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "res-string-format-mixed",
        code = "RES_STRING_FORMAT_MIXED",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.RESOURCES,
        title = "Mixed format specifiers",
        description = "String mixes positional %1\$s and non-positional %s format specifiers.",
        rationale = "Resource defects break localization, theming or build-time shrinking " +
            "and are cheap to fix at the source.",
        badExample = "%s has %1\$d items",
        goodExample = "%1\$s has %2\$d items",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for ((lineNumber, line) in TextSearch.numberedLines(file.text)) {
            context.checkCancelled()
            if (!line.contains("%")) continue
            val positional = POSITIONAL.containsMatchIn(line)
            val plain = PLAIN.containsMatchIn(line)
            if (positional && plain) {
                context.report(
                    descriptor,
                    file.lineSpan(lineNumber),
                    "String mixes positional and non-positional format specifiers",
                )
            }
        }
    }

    private companion object {
        val POSITIONAL: Regex = Regex("""%\d+\$[a-zA-Z]""")
        val PLAIN: Regex = Regex("""%(?![\d%])\d*[a-zA-Z]""")
    }
}

/**
 * String resource starts or ends with whitespace that translators may trim.
 */
public class ResStringTrailingSpaceRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "res-string-trailing-space",
        code = "RES_STRING_TRAILING_SPACE",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.RESOURCES,
        title = "String with trailing space",
        description = "String resource starts or ends with whitespace that translators may trim.",
        rationale = "Resource defects break localization, theming or build-time shrinking " +
            "and are cheap to fix at the source.",
        badExample = "<string name=\"a\"> Hello </string>",
        goodExample = "<string name=\"a\">Hello</string>",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(file.text, PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "String resource has leading/trailing whitespace")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("<string[^>]*>(\\s[^<]*|[^<]*\\s)</string>")
    }
}

/**
 * Apostrophe in a string resource must be escaped or the value quoted.
 */
public class ResUnescapedApostropheRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "res-unescaped-apostrophe",
        code = "RES_UNESCAPED_APOSTROPHE",
        severity = severityOverride ?: Severity.ERROR,
        category = RuleCategory.RESOURCES,
        title = "Unescaped apostrophe in string",
        description = "Apostrophe in a string resource must be escaped or the value quoted.",
        rationale = "Resource defects break localization, theming or build-time shrinking " +
            "and are cheap to fix at the source.",
        badExample = "<string name=\"a\">don't</string>",
        goodExample = "<string name=\"a\">don\\'t</string>",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(file.text, PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Unescaped apostrophe in string resource")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("<string[^>]*>[^<]*'[a-z]")
    }
}

/**
 * Raw & in XML must be written as &amp;.
 */
public class ResUnescapedAmpersandRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "res-unescaped-ampersand",
        code = "RES_UNESCAPED_AMPERSAND",
        severity = severityOverride ?: Severity.ERROR,
        category = RuleCategory.RESOURCES,
        title = "Unescaped ampersand",
        description = "Raw & in XML must be written as &amp;.",
        rationale = "Resource defects break localization, theming or build-time shrinking " +
            "and are cheap to fix at the source.",
        badExample = "Tom & Jerry",
        goodExample = "Tom &amp; Jerry",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(file.text, PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Unescaped & in XML; use &amp;")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("&(?!(amp|lt|gt|quot|apos|#\\d+);)")
    }
}

/**
 * Color named like color1/red2 carries no semantic meaning for theming.
 */
public class ResColorNameGenericRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "res-color-name-generic",
        code = "RES_COLOR_NAME_GENERIC",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.RESOURCES,
        title = "Generic color name",
        description = "Color named like color1/red2 carries no semantic meaning for theming.",
        rationale = "Resource defects break localization, theming or build-time shrinking " +
            "and are cheap to fix at the source.",
        badExample = "<color name=\"color1\">",
        goodExample = "<color name=\"primary\">",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(file.text, PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Color name " + match.group(1) + " is not semantic")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("<color name=\\\"([a-z]+\\d+)\\\"")
    }
}

/**
 * Style names should be PascalCase, optionally dot-separated.
 */
public class ResStyleNameNotPascalRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "res-style-name-not-pascal",
        code = "RES_STYLE_NAME_NOT_PASCAL",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.RESOURCES,
        title = "Style name not PascalCase",
        description = "Style names should be PascalCase, optionally dot-separated.",
        rationale = "Resource defects break localization, theming or build-time shrinking " +
            "and are cheap to fix at the source.",
        badExample = "<style name=\"my_style\">",
        goodExample = "<style name=\"MyStyle\">",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(file.text, PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Style name " + match.group(1) + " should be PascalCase")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("<style name=\\\"([a-z][a-z0-9_.]*)\\\"")
    }
}

/**
 * @+id creates an id; references to existing ids should use @id.
 */
public class ResIdReferencePlusRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "res-id-reference-plus",
        code = "RES_ID_REFERENCE_PLUS",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.RESOURCES,
        title = "@+id used as reference",
        description = "@+id creates an id; references to existing ids should use @id.",
        rationale = "Resource defects break localization, theming or build-time shrinking " +
            "and are cheap to fix at the source.",
        badExample = "android:layout_below=\"@+id/title\"",
        goodExample = "android:layout_below=\"@id/title\"",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(file.text, PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Use @id/ when referencing an existing id")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("layout_(?:below|above|to\\w+Of|align\\w+)=\\\"@\\+id/")
    }
}

/**
 * @android:color literals bypass the app theme.
 */
public class ResAndroidColorHardcodedRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "res-android-color-hardcoded",
        code = "RES_ANDROID_COLOR_HARDCODED",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.RESOURCES,
        title = "System color hardcoded",
        description = "@android:color literals bypass the app theme.",
        rationale = "Resource defects break localization, theming or build-time shrinking " +
            "and are cheap to fix at the source.",
        badExample = "@android:color/black",
        goodExample = "@color/on_background or ?attr",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(file.text, PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "System color " + match.value + " bypasses the app theme")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("@android:color/\\w+")
    }
}

/**
 * Dimension resource uses px instead of dp/sp.
 */
public class ResDimenPxRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "res-dimen-px",
        code = "RES_DIMEN_PX",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.RESOURCES,
        title = "Dimen in px",
        description = "Dimension resource uses px instead of dp/sp.",
        rationale = "Resource defects break localization, theming or build-time shrinking " +
            "and are cheap to fix at the source.",
        badExample = "<dimen name=\"pad\">16px</dimen>",
        goodExample = "<dimen name=\"pad\">16dp</dimen>",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(file.text, PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Dimen in px does not scale with density")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("<dimen[^>]*>\\d+px</dimen>")
    }
}

/**
 * Bool resources read better with is_/has_/should_ prefixes.
 */
public class ResBoolNamePrefixRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "res-bool-name-prefix",
        code = "RES_BOOL_NAME_PREFIX",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.RESOURCES,
        title = "Bool resource naming",
        description = "Bool resources read better with is_/has_/should_ prefixes.",
        rationale = "Resource defects break localization, theming or build-time shrinking " +
            "and are cheap to fix at the source.",
        badExample = "<bool name=\"enabled\">",
        goodExample = "<bool name=\"is_enabled\">",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(file.text, PATTERN)) {
            context.checkCancelled()
            context.report(
                descriptor,
                match.span(file),
                "Bool name " + match.group(1) + " should start with is_/has_/should_",
            )
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("<bool name=\\\"(?!(is_|has_|should_|can_))([a-z_]+)\\\"")
    }
}

/**
 * Empty <string-array> is dead weight or a missing translation.
 */
public class ResArrayEmptyRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "res-array-empty",
        code = "RES_ARRAY_EMPTY",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.RESOURCES,
        title = "Empty string-array",
        description = "Empty <string-array> is dead weight or a missing translation.",
        rationale = "Resource defects break localization, theming or build-time shrinking " +
            "and are cheap to fix at the source.",
        badExample = "<string-array name=\"a\"></string-array>",
        goodExample = "add items or remove",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(file.text, PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Empty string-array resource")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("<string-array[^>]*>\\s*</string-array>")
    }
}

/**
 * HTML markup in string resources is fragile; use spans or separate strings.
 */
public class ResStringHtmlTagRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "res-string-html-tag",
        code = "RES_STRING_HTML_TAG",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.RESOURCES,
        title = "HTML tag in string",
        description = "HTML markup in string resources is fragile; use spans or separate strings.",
        rationale = "Resource defects break localization, theming or build-time shrinking " +
            "and are cheap to fix at the source.",
        badExample = "<string name=\"a\">Hello <b>world</b></string>",
        goodExample = "plain text with placeholders",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(file.text, PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "HTML markup inside string resource")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("<string[^>]*>[^<]*<(b|i|u|br|font)\\b")
    }
}

/**
 * Launcher icons belong in mipmap; referencing @mipmap from layouts is unusual.
 */
public class ResDrawableReferenceMipmapRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "res-drawable-reference-mipmap",
        code = "RES_DRAWABLE_REFERENCE_MIPMAP",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.RESOURCES,
        title = "Mipmap referenced as drawable",
        description = "Launcher icons belong in mipmap; referencing @mipmap from layouts is unusual.",
        rationale = "Resource defects break localization, theming or build-time shrinking " +
            "and are cheap to fix at the source.",
        badExample = "android:src=\"@mipmap/ic_launcher\"",
        goodExample = "use a drawable asset",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(file.text, PATTERN)) {
            context.checkCancelled()
            context.report(
                descriptor,
                match.span(file),
                "Mipmap reference " + match.value + " outside the launcher icon",
            )
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("@(mipmap)/")
    }
}

/**
 * A Theme.* style without parent loses platform defaults.
 */
public class ResThemeParentMissingRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "res-theme-parent-missing",
        code = "RES_THEME_PARENT_MISSING",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.RESOURCES,
        title = "Theme style without parent",
        description = "A Theme.* style without parent loses platform defaults.",
        rationale = "Resource defects break localization, theming or build-time shrinking " +
            "and are cheap to fix at the source.",
        badExample = "<style name=\"Theme.App\">",
        goodExample = "<style name=\"Theme.App\" parent=\"android:Theme.Material\">",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (tag in XmlScanner.tagsNamed(file.text, "style")) {
            context.checkCancelled()
            val name = tag.attrValue("name") ?: continue
            if (name.startsWith("Theme.") && !tag.hasAttr("parent")) {
                context.report(
                    descriptor,
                    tag.span(file),
                    "Theme style \"$name\" declares no parent",
                )
            }
        }
    }
}

/**
 * Two string resources hold the same value; one is probably redundant.
 */
public class ResDuplicateStringValueRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "res-duplicate-string-value",
        code = "RES_DUPLICATE_STRING_VALUE",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.RESOURCES,
        title = "Duplicate string values",
        description = "Two string resources hold the same value; one is probably redundant.",
        rationale = "Resource defects break localization, theming or build-time shrinking " +
            "and are cheap to fix at the source.",
        badExample = "app_name and title both Hello",
        goodExample = "reuse one resource",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val pattern = Regex("""<string name="([^"]+)">([^<]+)</string>""")
        val seen = HashMap<String, String>()
        for (match in pattern.findAll(file.text)) {
            context.checkCancelled()
            val name = match.groupValues[1]
            val value = match.groupValues[2].trim()
            val previous = seen.put(value, name)
            if (previous != null && value.isNotEmpty()) {
                context.report(
                    descriptor,
                    file.span(match.range.first, match.range.last + 1),
                    "String \"$name\" duplicates \"$previous\"",
                )
            }
        }
    }
}

/**
 * Negative dimension resource is usually a layout workaround.
 */
public class ResIntegerNegativeDimenRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "res-integer-negative-dimen",
        code = "RES_INTEGER_NEGATIVE_DIMEN",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.RESOURCES,
        title = "Negative dimen",
        description = "Negative dimension resource is usually a layout workaround.",
        rationale = "Resource defects break localization, theming or build-time shrinking " +
            "and are cheap to fix at the source.",
        badExample = "<dimen name=\"overlap\">-8dp</dimen>",
        goodExample = "positive spacing or restructure",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(file.text, PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Negative dimen resource")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("<dimen[^>]*>-\\d+dp</dimen>")
    }
}

/**
 * String ends with a space or colon suggesting runtime concatenation, which breaks translation.
 */
public class ResStringConcatPlaceholderRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "res-string-concat-placeholder",
        code = "RES_STRING_CONCAT_PLACEHOLDER",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.RESOURCES,
        title = "String with concatenation hint",
        description = "String ends with a space or colon suggesting runtime concatenation, which breaks translation.",
        rationale = "Resource defects break localization, theming or build-time shrinking " +
            "and are cheap to fix at the source.",
        badExample = "<string name=\"a\">Hello </string> + name",
        goodExample = "<string name=\"a\">Hello %1\$s</string>",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(file.text, PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "String looks built for concatenation; use placeholders")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("<string[^>]*>[^<]*[: ]</string>")
    }
}

/**
 * Custom <attr> without format accepts any value and loses type checking.
 */
public class ResAttrFormatMissingRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "res-attr-format-missing",
        code = "RES_ATTR_FORMAT_MISSING",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.RESOURCES,
        title = "Custom attr without format",
        description = "Custom <attr> without format accepts any value and loses type checking.",
        rationale = "Resource defects break localization, theming or build-time shrinking " +
            "and are cheap to fix at the source.",
        badExample = "<attr name=\"custom\" />",
        goodExample = "<attr name=\"custom\" format=\"color\" />",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (tag in XmlScanner.tags(file.text)) {
            context.checkCancelled()
            if (tag.isEndTag || tag.localName != "attr") continue
            if (tag.hasAttr("format")) continue
            val span = tag.span(file)
            val insertAt = tag.attributeInsertOffset
            val fix = QuickFix(
                title = "Add format",
                edits = listOf(
                    TextEdit(
                        file.span(insertAt, insertAt),
                        " format=\"string\"",
                    ),
                ),
            )
            context.report(descriptor, span, "Custom attr should declare a format", fix)
        }
    }
}

/**
 * All resources rules in this file.
 */
public fun resourceRules(): List<ExpansionRule> = listOf(
    ResHardcodedTextRule(),
    ResHardcodedHintRule(),
    ResHardcodedColorRule(),
    ResHardcodedDimensionRule(),
    ResStringNameNotSnakeRule(),
    ResPluralsMissingOtherRule(),
    ResStringFormatMixedRule(),
    ResStringTrailingSpaceRule(),
    ResUnescapedApostropheRule(),
    ResUnescapedAmpersandRule(),
    ResColorNameGenericRule(),
    ResStyleNameNotPascalRule(),
    ResIdReferencePlusRule(),
    ResAndroidColorHardcodedRule(),
    ResDimenPxRule(),
    ResBoolNamePrefixRule(),
    ResArrayEmptyRule(),
    ResStringHtmlTagRule(),
    ResDrawableReferenceMipmapRule(),
    ResThemeParentMissingRule(),
    ResDuplicateStringValueRule(),
    ResIntegerNegativeDimenRule(),
    ResStringConcatPlaceholderRule(),
    ResAttrFormatMissingRule(),
)
