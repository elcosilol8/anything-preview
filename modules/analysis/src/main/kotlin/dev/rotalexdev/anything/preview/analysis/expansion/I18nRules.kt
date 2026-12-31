package dev.rotalexdev.anything.preview.analysis.expansion

import dev.rotalexdev.anything.preview.analysis.AnalysisFile
import dev.rotalexdev.anything.preview.analysis.QuickFix
import dev.rotalexdev.anything.preview.analysis.Severity
import dev.rotalexdev.anything.preview.analysis.TextEdit

/*
 * internationalization rules. Each rule is a descriptor plus a lexical check;
 * spans point at the offending text and quick fixes are offered only when
 * the replacement is mechanical and safe.
 */

/**
 * Literal android:text cannot be translated.
 */
public class I18nHardcodedTextXmlRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "i18n-hardcoded-text-xml",
        code = "I18N_HARDCODED_TEXT_XML",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.I18N,
        title = "Hardcoded text in layout",
        description = "Literal android:text cannot be translated.",
        rationale = "Internationalization defects break other locales, plural rules or right-to-left layouts.",
        badExample = "android:text=\"Settings\"",
        goodExample = "android:text=\"@string/settings\"",
        extensions = setOf("xml", "kt", "java"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (tag in XmlScanner.tags(file.text)) {
            context.checkCancelled()
            if (tag.isEndTag) continue
            val attribute = tag.attr("text") ?: continue
            if (!VALUE_PATTERN.matches(attribute.value)) continue
            val span = file.span(attribute.valueStart, attribute.valueEnd)
            context.report(descriptor, span, "Hardcoded text; use @string")
        }
    }

    private companion object {
        val VALUE_PATTERN: Regex = Regex("(?!@|\\?|\\{\\{).+")
    }
}

/**
 * Concatenating translated fragments breaks word order in other locales.
 */
public class I18nStringConcatCodeRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "i18n-string-concat-code",
        code = "I18N_STRING_CONCAT_CODE",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.I18N,
        title = "String concatenation for UI",
        description = "Concatenating translated fragments breaks word order in other locales.",
        rationale = "Internationalization defects break other locales, plural rules or right-to-left layouts.",
        badExample = "getString(R.string.hello) + name",
        goodExample = "getString(R.string.hello_name, name)",
        extensions = setOf("xml", "kt", "java"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Concatenating translated strings breaks word order")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("getString\\([^)]*\\)\\s*\\+")
    }
}

/**
 * Manual singular/plural branching fails locales with more plural forms.
 */
public class I18nPluralHardcodedRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "i18n-plural-hardcoded",
        code = "I18N_PLURAL_HARDCODED",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.I18N,
        title = "Plural handled by if",
        description = "Manual singular/plural branching fails locales with more plural forms.",
        rationale = "Internationalization defects break other locales, plural rules or right-to-left layouts.",
        badExample = "if (count == 1) \"item\" else \"items\"",
        goodExample = "getQuantityString",
        extensions = setOf("xml", "kt", "java"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Manual plural handling; use plurals resource")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("==\\s*1\\s*\\)[^\\n]*(item|file|day|hour|minute|second)")
    }
}

/**
 * SimpleDateFormat without Locale uses device defaults unpredictably in tests.
 */
public class I18nDateFormatNoLocaleRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "i18n-date-format-no-locale",
        code = "I18N_DATE_FORMAT_NO_LOCALE",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.I18N,
        title = "DateFormat without locale",
        description = "SimpleDateFormat without Locale uses device defaults unpredictably in tests.",
        rationale = "Internationalization defects break other locales, plural rules or right-to-left layouts.",
        badExample = "SimpleDateFormat(\"yyyy-MM-dd\")",
        goodExample = "SimpleDateFormat(pattern, Locale.US) or DateTimeFormatter",
        extensions = setOf("xml", "kt", "java"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(file.text, PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "DateFormat without explicit Locale")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("SimpleDateFormat\\(\\s*\\\"[^\\\"]*\\\"\\s*\\)")
    }
}

/**
 * String.format without Locale produces locale-dependent decimals.
 */
public class I18nNumberFormatNoLocaleRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "i18n-number-format-no-locale",
        code = "I18N_NUMBER_FORMAT_NO_LOCALE",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.I18N,
        title = "Number format without locale",
        description = "String.format without Locale produces locale-dependent decimals.",
        rationale = "Internationalization defects break other locales, plural rules or right-to-left layouts.",
        badExample = "String.format(\"%.2f\", x)",
        goodExample = "String.format(Locale.US, ...) for data",
        extensions = setOf("xml", "kt", "java"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(file.text, PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "String.format without Locale")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("String\\.format\\(\\s*\\\"")
    }
}

/**
 * lowercase() without Locale breaks Turkish i.
 */
public class I18nLowercaseNoLocaleRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "i18n-lowercase-no-locale",
        code = "I18N_LOWERCASE_NO_LOCALE",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.I18N,
        title = "lowercase() without locale",
        description = "lowercase() without Locale breaks Turkish i.",
        rationale = "Internationalization defects break other locales, plural rules or right-to-left layouts.",
        badExample = "name.lowercase()",
        goodExample = "name.lowercase(Locale.ROOT) for identifiers",
        extensions = setOf("xml", "kt", "java"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "lowercase() without Locale (Turkish-i problem)")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\.lowercase\\(\\s*\\)")
    }
}

/**
 * uppercase() without Locale breaks Turkish i.
 */
public class I18nUppercaseNoLocaleRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "i18n-uppercase-no-locale",
        code = "I18N_UPPERCASE_NO_LOCALE",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.I18N,
        title = "uppercase() without locale",
        description = "uppercase() without Locale breaks Turkish i.",
        rationale = "Internationalization defects break other locales, plural rules or right-to-left layouts.",
        badExample = "name.uppercase()",
        goodExample = "name.uppercase(Locale.ROOT)",
        extensions = setOf("xml", "kt", "java"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "uppercase() without Locale")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\.uppercase\\(\\s*\\)")
    }
}

/**
 * Left/right attributes do not mirror in RTL; use start/end.
 */
public class I18nLeftRightAttrRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "i18n-left-right-attr",
        code = "I18N_LEFT_RIGHT_ATTR",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.I18N,
        title = "Left/right attribute",
        description = "Left/right attributes do not mirror in RTL; use start/end.",
        rationale = "Internationalization defects break other locales, plural rules or right-to-left layouts.",
        badExample = "android:layout_marginLeft",
        goodExample = "android:layout_marginStart",
        extensions = setOf("xml", "kt", "java"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(file.text, PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Use start/end for RTL mirroring")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("android:(layout_margin|padding|drawable)(Left|Right)=")
    }
}

/**
 * gravity=left/right does not mirror in RTL; use start/end.
 */
public class I18nGravityLeftRightRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "i18n-gravity-left-right",
        code = "I18N_GRAVITY_LEFT_RIGHT",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.I18N,
        title = "Gravity left/right",
        description = "gravity=left/right does not mirror in RTL; use start/end.",
        rationale = "Internationalization defects break other locales, plural rules or right-to-left layouts.",
        badExample = "android:gravity=\"left\"",
        goodExample = "android:gravity=\"start\"",
        extensions = setOf("xml", "kt", "java"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (tag in XmlScanner.tags(file.text)) {
            context.checkCancelled()
            if (tag.isEndTag) continue
            val attribute = tag.attr("gravity") ?: continue
            if (!VALUE_PATTERN.matches(attribute.value)) continue
            val span = file.span(attribute.valueStart, attribute.valueEnd)
            context.report(descriptor, span, "Gravity left/right; use start/end")
        }
    }

    private companion object {
        val VALUE_PATTERN: Regex = Regex(".*\\b(left|right)\\b.*")
    }
}

/**
 * textAlignment=textStart mirrors correctly; left does not.
 */
public class I18nTextAlignmentLeftRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "i18n-text-alignment-left",
        code = "I18N_TEXT_ALIGNMENT_LEFT",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.I18N,
        title = "textAlignment left",
        description = "textAlignment=textStart mirrors correctly; left does not.",
        rationale = "Internationalization defects break other locales, plural rules or right-to-left layouts.",
        badExample = "android:textAlignment=\"textLeft\"",
        goodExample = "android:textAlignment=\"textStart\"",
        extensions = setOf("xml", "kt", "java"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (tag in XmlScanner.tags(file.text)) {
            context.checkCancelled()
            if (tag.isEndTag) continue
            val attribute = tag.attr("textAlignment") ?: continue
            if (!VALUE_PATTERN.matches(attribute.value)) continue
            val span = file.span(attribute.valueStart, attribute.valueEnd)
            context.report(descriptor, span, "Use textStart/textEnd for RTL")
        }
    }

    private companion object {
        val VALUE_PATTERN: Regex = Regex("textLeft|textRight")
    }
}

/**
 * Application without supportsRtl will not mirror layouts.
 */
public class I18nSupportsRtlMissingRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "i18n-supports-rtl-missing",
        code = "I18N_SUPPORTS_RTL_MISSING",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.I18N,
        title = "supportsRtl missing",
        description = "Application without supportsRtl will not mirror layouts.",
        rationale = "Internationalization defects break other locales, plural rules or right-to-left layouts.",
        badExample = "<application> without supportsRtl",
        goodExample = "android:supportsRtl=\"true\"",
        extensions = setOf("xml", "kt", "java"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (tag in XmlScanner.tags(file.text)) {
            context.checkCancelled()
            if (tag.isEndTag || tag.localName != "application") continue
            if (tag.hasAttr("supportsRtl")) continue
            val span = tag.span(file)
            val insertAt = tag.attributeInsertOffset
            val fix = QuickFix(
                title = "Add supportsRtl",
                edits = listOf(
                    TextEdit(
                        file.span(insertAt, insertAt),
                        " android:supportsRtl=\"true\"",
                    ),
                ),
            )
            context.report(descriptor, span, "Application should declare supportsRtl", fix)
        }
    }
}

/**
 * values-in/iw/ji use legacy language codes; modern codes are id/he/yi.
 */
public class I18nLegacyLocaleCodeRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "i18n-legacy-locale-code",
        code = "I18N_LEGACY_LOCALE_CODE",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.I18N,
        title = "Legacy locale code",
        description = "values-in/iw/ji use legacy language codes; modern codes are id/he/yi.",
        rationale = "Internationalization defects break other locales, plural rules or right-to-left layouts.",
        badExample = "values-in/strings.xml",
        goodExample = "values-id/strings.xml",
        extensions = setOf("xml", "kt", "java"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val legacy = listOf("values-in", "values-iw", "values-ji", "values-jw")
        for (code in legacy) {
            context.checkCancelled()
            if (code in file.path) {
                context.reportFile(
                    descriptor,
                    "Legacy locale folder $code; use the modern language code",
                )
            }
        }
    }
}

/**
 * Literal % in a formatted string must be %% or it crashes String.format.
 */
public class I18nStringFormatPercentRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "i18n-string-format-percent",
        code = "I18N_STRING_FORMAT_PERCENT",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.I18N,
        title = "Percent sign in string",
        description = "Literal % in a formatted string must be %% or it crashes String.format.",
        rationale = "Internationalization defects break other locales, plural rules or right-to-left layouts.",
        badExample = "<string name=\"a\">100% done %1\$s</string>",
        goodExample = "100%% done %1\$s",
        extensions = setOf("xml", "kt", "java"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for ((lineNumber, line) in TextSearch.numberedLines(file.text)) {
            context.checkCancelled()
            if (!line.contains("%")) continue
            val hasFormat = Regex("""%\d+\$""").containsMatchIn(line)
            val hasBare = Regex("""%(?![%\d])""").containsMatchIn(line)
            if (hasFormat && hasBare) {
                context.report(
                    descriptor,
                    file.lineSpan(lineNumber),
                    "Bare % in formatted string; escape as %%",
                )
            }
        }
    }
}

/**
 * Hardcoded $/€ in UI strings breaks locales and currencies.
 */
public class I18nCurrencyHardcodedRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "i18n-currency-hardcoded",
        code = "I18N_CURRENCY_HARDCODED",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.I18N,
        title = "Hardcoded currency symbol",
        description = "Hardcoded \$/€ in UI strings breaks locales and currencies.",
        rationale = "Internationalization defects break other locales, plural rules or right-to-left layouts.",
        badExample = "Text(\"\$\" + price)",
        goodExample = "NumberFormat.getCurrencyInstance()",
        extensions = setOf("xml", "kt", "java"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(file.text, PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Hardcoded currency symbol; use NumberFormat")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\\"[\$€£¥]\\\"")
    }
}

/**
 * HH:mm pattern ignores user 12/24h preference.
 */
public class I18nTimeFormat24hRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "i18n-time-format-24h",
        code = "I18N_TIME_FORMAT_24H",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.I18N,
        title = "Hardcoded 24h time pattern",
        description = "HH:mm pattern ignores user 12/24h preference.",
        rationale = "Internationalization defects break other locales, plural rules or right-to-left layouts.",
        badExample = "SimpleDateFormat(\"HH:mm\")",
        goodExample = "DateFormat.getTimeFormat(context)",
        extensions = setOf("xml", "kt", "java"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(file.text, PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Hardcoded 24-hour pattern; respect user preference")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\\"HH:mm")
    }
}

/**
 * Assuming Sunday/Monday start breaks locales.
 */
public class I18nFirstDayOfWeekRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "i18n-first-day-of-week",
        code = "I18N_FIRST_DAY_OF_WEEK",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.I18N,
        title = "Hardcoded first day of week",
        description = "Assuming Sunday/Monday start breaks locales.",
        rationale = "Internationalization defects break other locales, plural rules or right-to-left layouts.",
        badExample = "Calendar.SUNDAY as week start",
        goodExample = "Calendar.getInstance(locale).firstDayOfWeek",
        extensions = setOf("xml", "kt", "java"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Hardcoded first day of week")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("Calendar\\.(SUNDAY|MONDAY)\\b")
    }
}

/**
 * Distance units differ by locale; format with ICU MeasureFormat.
 */
public class I18nMeasurementUnitsRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "i18n-measurement-units",
        code = "I18N_MEASUREMENT_UNITS",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.I18N,
        title = "Hardcoded km/miles",
        description = "Distance units differ by locale; format with ICU MeasureFormat.",
        rationale = "Internationalization defects break other locales, plural rules or right-to-left layouts.",
        badExample = "\"\$km km\"",
        goodExample = "MeasureFormat with locale",
        extensions = setOf("xml", "kt", "java"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(file.text, PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Hardcoded measurement unit; use locale formatting")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\\"[^\\\"]*\\b(km|miles|kg|lbs)\\b[^\\\"]*\\\"")
    }
}

/**
 * Phone number grouping differs by country.
 */
public class I18nPhoneFormatRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "i18n-phone-format",
        code = "I18N_PHONE_FORMAT",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.I18N,
        title = "Hardcoded phone format",
        description = "Phone number grouping differs by country.",
        rationale = "Internationalization defects break other locales, plural rules or right-to-left layouts.",
        badExample = "Regex phone grouping",
        goodExample = "PhoneNumberUtils.formatNumber",
        extensions = setOf("xml", "kt", "java"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Verify phone formatting is locale-aware")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("PhoneNumberUtils|formatPhoneNumber")
    }
}

/**
 * Explicit bidi controls in strings can spoof UI text (Trojan Source).
 */
public class I18nBidiControlRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "i18n-bidi-control",
        code = "I18N_BIDI_CONTROL",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.I18N,
        title = "Bidi control characters",
        description = "Explicit bidi controls in strings can spoof UI text (Trojan Source).",
        rationale = "Internationalization defects break other locales, plural rules or right-to-left layouts.",
        badExample = "U+202E in string",
        goodExample = "remove bidi controls",
        extensions = setOf("xml", "kt", "java"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val controls = listOf(
            '\u202A', '\u202B', '\u202C', '\u202D', '\u202E',
            '\u2066', '\u2067', '\u2068', '\u2069',
        )
        for ((index, ch) in file.text.withIndex()) {
            context.checkCancelled()
            if (ch in controls) {
                context.report(
                    descriptor,
                    file.span(index, index + 1),
                    "Bidi control character U+${ch.code.toString(16).uppercase()}",
                )
            }
        }
    }
}

/**
 * Zero-width characters in source/strings are invisible and confusing.
 */
public class I18nZeroWidthRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "i18n-zero-width",
        code = "I18N_ZERO_WIDTH",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.I18N,
        title = "Zero-width characters",
        description = "Zero-width characters in source/strings are invisible and confusing.",
        rationale = "Internationalization defects break other locales, plural rules or right-to-left layouts.",
        badExample = "U+200B in string",
        goodExample = "remove zero-width characters",
        extensions = setOf("xml", "kt", "java"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val controls = listOf('\u200B', '\u200C', '\u200D', '\uFEFF')
        for ((index, ch) in file.text.withIndex()) {
            context.checkCancelled()
            if (ch in controls && index > 0) {
                context.report(
                    descriptor,
                    file.span(index, index + 1),
                    "Zero-width character U+${ch.code.toString(16).uppercase()}",
                )
            }
        }
    }
}

/**
 * Brand names and URLs should be translatable=false to save translator effort.
 */
public class I18nTranslatableFalseMissingRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "i18n-translatable-false-missing",
        code = "I18N_TRANSLATABLE_FALSE_MISSING",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.I18N,
        title = "Non-translatable string",
        description = "Brand names and URLs should be translatable=false to save translator effort.",
        rationale = "Internationalization defects break other locales, plural rules or right-to-left layouts.",
        badExample = "<string name=\"brand\">Acme</string>",
        goodExample = "translatable=\"false\"",
        extensions = setOf("xml", "kt", "java"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(file.text, PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Consider translatable=false for brand/URL strings")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("<string name=\\\"(brand|app_name|url|api_url)\\\"(?![^>]*translatable)")
    }
}

/**
 * Strings over 400 chars are hard to translate and review; split them.
 */
public class I18nStringTooLongRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "i18n-string-too-long",
        code = "I18N_STRING_TOO_LONG",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.I18N,
        title = "Very long string resource",
        description = "Strings over 400 chars are hard to translate and review; split them.",
        rationale = "Internationalization defects break other locales, plural rules or right-to-left layouts.",
        badExample = "500-char string",
        goodExample = "split into paragraphs",
        extensions = setOf("xml", "kt", "java"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val pattern = Regex("""<string name="([^"]+)">([^<]{400,})</string>""")
        for (match in pattern.findAll(file.text)) {
            context.checkCancelled()
            context.report(
                descriptor,
                file.span(match.range.first, match.range.last + 1),
                "String ${match.groupValues[1]} is ${match.groupValues[2].length} chars",
            )
        }
    }
}

/**
 * Forcing ltr prevents RTL mirroring.
 */
public class I18nLayoutDirectionLtrRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "i18n-layout-direction-ltr",
        code = "I18N_LAYOUT_DIRECTION_LTR",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.I18N,
        title = "layoutDirection ltr forced",
        description = "Forcing ltr prevents RTL mirroring.",
        rationale = "Internationalization defects break other locales, plural rules or right-to-left layouts.",
        badExample = "android:layoutDirection=\"ltr\"",
        goodExample = "remove or use locale",
        extensions = setOf("xml", "kt", "java"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (tag in XmlScanner.tags(file.text)) {
            context.checkCancelled()
            if (tag.isEndTag) continue
            val attribute = tag.attr("layoutDirection") ?: continue
            if (!VALUE_PATTERN.matches(attribute.value)) continue
            val span = file.span(attribute.valueStart, attribute.valueEnd)
            context.report(descriptor, span, "layoutDirection forced to ltr")
        }
    }

    private companion object {
        val VALUE_PATTERN: Regex = Regex("ltr")
    }
}

/**
 * Forcing textDirection ltr breaks RTL text.
 */
public class I18nTextDirectionLtrRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "i18n-text-direction-ltr",
        code = "I18N_TEXT_DIRECTION_LTR",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.I18N,
        title = "textDirection ltr forced",
        description = "Forcing textDirection ltr breaks RTL text.",
        rationale = "Internationalization defects break other locales, plural rules or right-to-left layouts.",
        badExample = "android:textDirection=\"ltr\"",
        goodExample = "anyRtl or locale",
        extensions = setOf("xml", "kt", "java"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (tag in XmlScanner.tags(file.text)) {
            context.checkCancelled()
            if (tag.isEndTag) continue
            val attribute = tag.attr("textDirection") ?: continue
            if (!VALUE_PATTERN.matches(attribute.value)) continue
            val span = file.span(attribute.valueStart, attribute.valueEnd)
            context.report(descriptor, span, "textDirection forced to ltr")
        }
    }

    private companion object {
        val VALUE_PATTERN: Regex = Regex("ltr")
    }
}

/**
 * All internationalization rules in this file.
 */
public fun i18nRules(): List<ExpansionRule> = listOf(
    I18nHardcodedTextXmlRule(),
    I18nStringConcatCodeRule(),
    I18nPluralHardcodedRule(),
    I18nDateFormatNoLocaleRule(),
    I18nNumberFormatNoLocaleRule(),
    I18nLowercaseNoLocaleRule(),
    I18nUppercaseNoLocaleRule(),
    I18nLeftRightAttrRule(),
    I18nGravityLeftRightRule(),
    I18nTextAlignmentLeftRule(),
    I18nSupportsRtlMissingRule(),
    I18nLegacyLocaleCodeRule(),
    I18nStringFormatPercentRule(),
    I18nCurrencyHardcodedRule(),
    I18nTimeFormat24hRule(),
    I18nFirstDayOfWeekRule(),
    I18nMeasurementUnitsRule(),
    I18nPhoneFormatRule(),
    I18nBidiControlRule(),
    I18nZeroWidthRule(),
    I18nTranslatableFalseMissingRule(),
    I18nStringTooLongRule(),
    I18nLayoutDirectionLtrRule(),
    I18nTextDirectionLtrRule(),
)
