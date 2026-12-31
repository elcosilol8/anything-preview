package dev.rotalexdev.anything.preview.analysis.expansion

import dev.rotalexdev.anything.preview.analysis.AnalysisFile
import dev.rotalexdev.anything.preview.analysis.QuickFix
import dev.rotalexdev.anything.preview.analysis.Severity
import dev.rotalexdev.anything.preview.analysis.TextEdit

/*
 * accessibility (XML) rules. Each rule is a descriptor plus a lexical check;
 * spans point at the offending text and quick fixes are offered only when
 * the replacement is mechanical and safe.
 */

/**
 * ImageView has no android:contentDescription, so screen readers announce nothing useful.
 */
public class A11yImageNoDescriptionRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "a11y-image-no-description",
        code = "A11Y_IMAGE_NO_DESCRIPTION",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.ACCESSIBILITY,
        title = "ImageView without contentDescription",
        description = "ImageView has no android:contentDescription, so screen readers announce nothing useful.",
        rationale = "Accessibility defects exclude users who rely on screen readers, switch access or large text.",
        badExample = "<ImageView android:src=\"@drawable/cat\" />",
        goodExample = "<ImageView android:src=\"@drawable/cat\" android:contentDescription=\"@string/cat\" />",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (tag in XmlScanner.tags(file.text)) {
            context.checkCancelled()
            if (tag.isEndTag || tag.localName != "ImageView") continue
            if (tag.hasAttr("contentDescription")) continue
            if (tag.hasAttr("importantForAccessibility")) continue
            val span = tag.span(file)
            val insertAt = tag.attributeInsertOffset
            val fix = QuickFix(
                title = "Add contentDescription",
                edits = listOf(
                    TextEdit(
                        file.span(insertAt, insertAt),
                        " android:contentDescription=\"@string/image_description\"",
                    ),
                ),
            )
            context.report(descriptor, span, "ImageView is missing android:contentDescription", fix)
        }
    }
}

/**
 * ImageButton has no android:contentDescription; its action is invisible to screen readers.
 */
public class A11yImageButtonNoDescriptionRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "a11y-image-button-no-description",
        code = "A11Y_IMAGE_BUTTON_NO_DESCRIPTION",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.ACCESSIBILITY,
        title = "ImageButton without contentDescription",
        description = "ImageButton has no android:contentDescription; its action is invisible to screen readers.",
        rationale = "Accessibility defects exclude users who rely on screen readers, switch access or large text.",
        badExample = "<ImageButton android:src=\"@drawable/ic_share\" />",
        goodExample = "<ImageButton android:src=\"@drawable/ic_share\" android:contentDescription=\"@string/share\" />",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (tag in XmlScanner.tags(file.text)) {
            context.checkCancelled()
            if (tag.isEndTag || tag.localName != "ImageButton") continue
            if (tag.hasAttr("contentDescription")) continue
            val span = tag.span(file)
            val insertAt = tag.attributeInsertOffset
            val fix = QuickFix(
                title = "Add contentDescription",
                edits = listOf(
                    TextEdit(
                        file.span(insertAt, insertAt),
                        " android:contentDescription=\"@string/action_description\"",
                    ),
                ),
            )
            context.report(descriptor, span, "ImageButton is missing android:contentDescription", fix)
        }
    }
}

/**
 * android:textSize uses dp, so text ignores the user's font-size setting; use sp.
 */
public class A11yTextSizeDpRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "a11y-text-size-dp",
        code = "A11Y_TEXT_SIZE_DP",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.ACCESSIBILITY,
        title = "textSize in dp instead of sp",
        description = "android:textSize uses dp, so text ignores the user's font-size setting; use sp.",
        rationale = "Accessibility defects exclude users who rely on screen readers, switch access or large text.",
        badExample = "android:textSize=\"16dp\"",
        goodExample = "android:textSize=\"16sp\"",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (tag in XmlScanner.tags(file.text)) {
            context.checkCancelled()
            if (tag.isEndTag) continue
            val attribute = tag.attr("textSize") ?: continue
            if (!VALUE_PATTERN.matches(attribute.value)) continue
            val span = file.span(attribute.valueStart, attribute.valueEnd)
            context.report(descriptor, span, "textSize should use sp so it scales with user font settings")
        }
    }

    private companion object {
        val VALUE_PATTERN: Regex = Regex("\\d+(\\.\\d+)?dp")
    }
}

/**
 * A clickable view declares a width or height below the 48dp minimum touch target.
 */
public class A11yTouchTargetTooSmallRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "a11y-touch-target-too-small",
        code = "A11Y_TOUCH_TARGET_TOO_SMALL",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.ACCESSIBILITY,
        title = "Touch target smaller than 48dp",
        description = "A clickable view declares a width or height below the 48dp minimum touch target.",
        rationale = "Accessibility defects exclude users who rely on screen readers, switch access or large text.",
        badExample = "android:layout_width=\"32dp\" android:clickable=\"true\"",
        goodExample = "android:layout_width=\"48dp\" android:clickable=\"true\"",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (tag in XmlScanner.tags(file.text)) {
            context.checkCancelled()
            if (tag.isEndTag) continue
            val clickable = tag.attrValue("clickable") == "true" ||
                tag.localName in CLICKABLE_TAGS
            if (!clickable) continue
            for (attrName in listOf("layout_width", "layout_height", "minWidth", "minHeight")) {
                val value = tag.attrValue(attrName) ?: continue
                val dp = value.removeSuffix("dp").toFloatOrNull() ?: continue
                if (value.endsWith("dp") && dp < 48f) {
                    context.report(
                        descriptor,
                        tag.span(file),
                        "Touch target $attrName is ${dp}dp, below the 48dp minimum",
                    )
                }
            }
        }
    }

    private companion object {
        val CLICKABLE_TAGS: Set<String> = setOf(
            "Button",
            "ImageButton",
            "CheckBox",
            "RadioButton",
            "Switch",
            "ToggleButton",
            "FloatingActionButton",
            "Chip",
        )
    }
}

/**
 * android:textSize below 12sp is hard to read for many users.
 */
public class A11yTextTooSmallRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "a11y-text-too-small",
        code = "A11Y_TEXT_TOO_SMALL",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.ACCESSIBILITY,
        title = "Text smaller than 12sp",
        description = "android:textSize below 12sp is hard to read for many users.",
        rationale = "Accessibility defects exclude users who rely on screen readers, switch access or large text.",
        badExample = "android:textSize=\"10sp\"",
        goodExample = "android:textSize=\"12sp\"",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (tag in XmlScanner.tags(file.text)) {
            context.checkCancelled()
            if (tag.isEndTag) continue
            val value = tag.attrValue("textSize") ?: continue
            val sp = value.removeSuffix("sp").toFloatOrNull() ?: continue
            if (value.endsWith("sp") && sp < 12f) {
                context.report(
                    descriptor,
                    tag.span(file),
                    "textSize ${sp}sp is below the 12sp readability floor",
                )
            }
        }
    }
}

/**
 * A clickable view has neither android:text nor android:contentDescription.
 */
public class A11yClickableNoLabelRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "a11y-clickable-no-label",
        code = "A11Y_CLICKABLE_NO_LABEL",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.ACCESSIBILITY,
        title = "Clickable view without label",
        description = "A clickable view has neither android:text nor android:contentDescription.",
        rationale = "Accessibility defects exclude users who rely on screen readers, switch access or large text.",
        badExample = "<View android:clickable=\"true\" />",
        goodExample = "<View android:clickable=\"true\" android:contentDescription=\"@string/open\" />",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (tag in XmlScanner.tags(file.text)) {
            context.checkCancelled()
            if (tag.isEndTag) continue
            if (tag.attrValue("clickable") != "true") continue
            if (tag.hasAttr("contentDescription") || tag.hasAttr("text")) continue
            context.report(
                descriptor,
                tag.span(file),
                "Clickable ${tag.localName} has no text or contentDescription",
            )
        }
    }
}

/**
 * contentDescription contains words like image, button or icon that screen readers already announce.
 */
public class A11yRedundantDescriptionRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "a11y-redundant-description",
        code = "A11Y_REDUNDANT_DESCRIPTION",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.ACCESSIBILITY,
        title = "Redundant word in contentDescription",
        description = "contentDescription contains words like image, button or icon that " +
            "screen readers already announce.",
        rationale = "Accessibility defects exclude users who rely on screen readers, switch access or large text.",
        badExample = "android:contentDescription=\"Share button\"",
        goodExample = "android:contentDescription=\"Share\"",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (tag in XmlScanner.tags(file.text)) {
            context.checkCancelled()
            if (tag.isEndTag) continue
            val attribute = tag.attr("contentDescription") ?: continue
            if (!VALUE_PATTERN.matches(attribute.value)) continue
            val span = file.span(attribute.valueStart, attribute.valueEnd)
            context.report(descriptor, span, "contentDescription should not repeat the view type (image/button/icon)")
        }
    }

    private companion object {
        val VALUE_PATTERN: Regex = Regex("(?i).*\\b(image|button|icon|picture|graphic)\\b.*")
    }
}

/**
 * A trailing period in contentDescription adds an awkward pause in screen readers.
 */
public class A11yDescriptionTrailingPeriodRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "a11y-description-trailing-period",
        code = "A11Y_DESCRIPTION_TRAILING_PERIOD",
        severity = severityOverride ?: Severity.HINT,
        category = RuleCategory.ACCESSIBILITY,
        title = "contentDescription ends with period",
        description = "A trailing period in contentDescription adds an awkward pause in screen readers.",
        rationale = "Accessibility defects exclude users who rely on screen readers, switch access or large text.",
        badExample = "android:contentDescription=\"Share.\"",
        goodExample = "android:contentDescription=\"Share\"",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (tag in XmlScanner.tags(file.text)) {
            context.checkCancelled()
            if (tag.isEndTag) continue
            val attribute = tag.attr("contentDescription") ?: continue
            if (!VALUE_PATTERN.matches(attribute.value)) continue
            val span = file.span(attribute.valueStart, attribute.valueEnd)
            context.report(descriptor, span, "contentDescription should not end with a period")
        }
    }

    private companion object {
        val VALUE_PATTERN: Regex = Regex(".*\\.")
    }
}

/**
 * EditText has no android:hint and no labelFor pointing at it, so its purpose is unclear.
 */
public class A11yEditTextNoHintRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "a11y-edit-text-no-hint",
        code = "A11Y_EDIT_TEXT_NO_HINT",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.ACCESSIBILITY,
        title = "EditText without hint or label",
        description = "EditText has no android:hint and no labelFor pointing at it, so its purpose is unclear.",
        rationale = "Accessibility defects exclude users who rely on screen readers, switch access or large text.",
        badExample = "<EditText android:id=\"@+id/email\" />",
        goodExample = "<EditText android:id=\"@+id/email\" android:hint=\"@string/email\" />",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (tag in XmlScanner.tags(file.text)) {
            context.checkCancelled()
            if (tag.isEndTag || tag.localName != "EditText") continue
            if (tag.hasAttr("hint")) continue
            if (tag.hasAttr("contentDescription")) continue
            val span = tag.span(file)
            val insertAt = tag.attributeInsertOffset
            val fix = QuickFix(
                title = "Add hint",
                edits = listOf(
                    TextEdit(
                        file.span(insertAt, insertAt),
                        " android:hint=\"@string/input_hint\"",
                    ),
                ),
            )
            context.report(descriptor, span, "EditText is missing android:hint", fix)
        }
    }
}

/**
 * CheckBox/RadioButton/Switch without android:text or contentDescription has no accessible name.
 */
public class A11yCheckableNoTextRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "a11y-checkable-no-text",
        code = "A11Y_CHECKABLE_NO_TEXT",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.ACCESSIBILITY,
        title = "Checkable without text",
        description = "CheckBox/RadioButton/Switch without android:text or contentDescription has no accessible name.",
        rationale = "Accessibility defects exclude users who rely on screen readers, switch access or large text.",
        badExample = "<CheckBox />",
        goodExample = "<CheckBox android:text=\"@string/agree\" />",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (tag in XmlScanner.tags(file.text)) {
            context.checkCancelled()
            if (tag.isEndTag) continue
            if (tag.localName !in CHECKABLE_TAGS) continue
            if (tag.hasAttr("text") || tag.hasAttr("contentDescription")) continue
            context.report(
                descriptor,
                tag.span(file),
                "${tag.localName} has no text or contentDescription",
            )
        }
    }

    private companion object {
        val CHECKABLE_TAGS: Set<String> = setOf(
            "CheckBox",
            "RadioButton",
            "Switch",
            "ToggleButton",
            "MaterialCheckBox",
            "MaterialRadioButton",
            "SwitchMaterial",
        )
    }
}

/**
 * SeekBar has no android:contentDescription describing what it adjusts.
 */
public class A11ySeekbarNoDescriptionRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "a11y-seekbar-no-description",
        code = "A11Y_SEEKBAR_NO_DESCRIPTION",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.ACCESSIBILITY,
        title = "SeekBar without contentDescription",
        description = "SeekBar has no android:contentDescription describing what it adjusts.",
        rationale = "Accessibility defects exclude users who rely on screen readers, switch access or large text.",
        badExample = "<SeekBar />",
        goodExample = "<SeekBar android:contentDescription=\"@string/volume\" />",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (tag in XmlScanner.tags(file.text)) {
            context.checkCancelled()
            if (tag.isEndTag || tag.localName != "SeekBar") continue
            if (tag.hasAttr("contentDescription")) continue
            val span = tag.span(file)
            val insertAt = tag.attributeInsertOffset
            val fix = QuickFix(
                title = "Add contentDescription",
                edits = listOf(
                    TextEdit(
                        file.span(insertAt, insertAt),
                        " android:contentDescription=\"@string/adjust\"",
                    ),
                ),
            )
            context.report(descriptor, span, "SeekBar is missing android:contentDescription", fix)
        }
    }
}

/**
 * ProgressBar has no android:contentDescription; loading state is not announced.
 */
public class A11yProgressNoDescriptionRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "a11y-progress-no-description",
        code = "A11Y_PROGRESS_NO_DESCRIPTION",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.ACCESSIBILITY,
        title = "ProgressBar without contentDescription",
        description = "ProgressBar has no android:contentDescription; loading state is not announced.",
        rationale = "Accessibility defects exclude users who rely on screen readers, switch access or large text.",
        badExample = "<ProgressBar />",
        goodExample = "<ProgressBar android:contentDescription=\"@string/loading\" />",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (tag in XmlScanner.tags(file.text)) {
            context.checkCancelled()
            if (tag.isEndTag || tag.localName != "ProgressBar") continue
            if (tag.hasAttr("contentDescription")) continue
            val span = tag.span(file)
            val insertAt = tag.attributeInsertOffset
            val fix = QuickFix(
                title = "Add contentDescription",
                edits = listOf(
                    TextEdit(
                        file.span(insertAt, insertAt),
                        " android:contentDescription=\"@string/loading\"",
                    ),
                ),
            )
            context.report(descriptor, span, "ProgressBar is missing android:contentDescription", fix)
        }
    }
}

/**
 * A focusable view without text or contentDescription is a silent stop for screen readers.
 */
public class A11yFocusableNoDescriptionRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "a11y-focusable-no-description",
        code = "A11Y_FOCUSABLE_NO_DESCRIPTION",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.ACCESSIBILITY,
        title = "Focusable view without description",
        description = "A focusable view without text or contentDescription is a silent stop for screen readers.",
        rationale = "Accessibility defects exclude users who rely on screen readers, switch access or large text.",
        badExample = "<View android:focusable=\"true\" />",
        goodExample = "<View android:focusable=\"true\" android:contentDescription=\"@string/details\" />",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (tag in XmlScanner.tags(file.text)) {
            context.checkCancelled()
            if (tag.isEndTag) continue
            if (tag.attrValue("focusable") != "true") continue
            if (tag.hasAttr("contentDescription") || tag.hasAttr("text")) continue
            context.report(
                descriptor,
                tag.span(file),
                "Focusable ${tag.localName} has no accessible name",
            )
        }
    }
}

/**
 * importantForAccessibility=no on a clickable view makes its action unreachable.
 */
public class A11yImportantNoOnClickableRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "a11y-important-no-on-clickable",
        code = "A11Y_IMPORTANT_NO_ON_CLICKABLE",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.ACCESSIBILITY,
        title = "Clickable hidden from accessibility",
        description = "importantForAccessibility=no on a clickable view makes its action unreachable.",
        rationale = "Accessibility defects exclude users who rely on screen readers, switch access or large text.",
        badExample = "android:clickable=\"true\" android:importantForAccessibility=\"no\"",
        goodExample = "android:clickable=\"true\"",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (tag in XmlScanner.tags(file.text)) {
            context.checkCancelled()
            if (tag.isEndTag) continue
            if (tag.attrValue("importantForAccessibility") != "no") continue
            val interactive = tag.attrValue("clickable") == "true" ||
                tag.attrValue("focusable") == "true"
            if (!interactive) continue
            context.report(
                descriptor,
                tag.span(file),
                "Interactive ${tag.localName} is hidden from accessibility services",
            )
        }
    }
}

/**
 * android:alpha below 0.5 on a text view usually fails contrast requirements.
 */
public class A11yLowAlphaTextRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "a11y-low-alpha-text",
        code = "A11Y_LOW_ALPHA_TEXT",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.ACCESSIBILITY,
        title = "Text with very low alpha",
        description = "android:alpha below 0.5 on a text view usually fails contrast requirements.",
        rationale = "Accessibility defects exclude users who rely on screen readers, switch access or large text.",
        badExample = "android:alpha=\"0.3\"",
        goodExample = "android:alpha=\"0.87\"",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (tag in XmlScanner.tags(file.text)) {
            context.checkCancelled()
            if (tag.isEndTag) continue
            if (!tag.hasAttr("text")) continue
            val alpha = tag.attrValue("alpha")?.toFloatOrNull() ?: continue
            if (alpha < 0.5f) {
                context.report(
                    descriptor,
                    tag.span(file),
                    "Text alpha $alpha likely fails contrast requirements",
                )
            }
        }
    }
}

/**
 * The same contentDescription value appears on multiple views in one layout.
 */
public class A11yDuplicateDescriptionRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "a11y-duplicate-description",
        code = "A11Y_DUPLICATE_DESCRIPTION",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.ACCESSIBILITY,
        title = "Duplicate contentDescription",
        description = "The same contentDescription value appears on multiple views in one layout.",
        rationale = "Accessibility defects exclude users who rely on screen readers, switch access or large text.",
        badExample = "two views with android:contentDescription=\"@string/share\"",
        goodExample = "distinct descriptions per action",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val seen = HashMap<String, XmlTag>()
        for (tag in XmlScanner.tags(file.text)) {
            context.checkCancelled()
            if (tag.isEndTag) continue
            val description = tag.attrValue("contentDescription") ?: continue
            val previous = seen.put(description, tag)
            if (previous != null) {
                context.report(
                    descriptor,
                    tag.span(file),
                    "Duplicate contentDescription \"$description\" in one layout",
                )
            }
        }
    }
}

/**
 * contentDescription equal to android:text makes screen readers announce it twice.
 */
public class A11yDescriptionEqualsTextRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "a11y-description-equals-text",
        code = "A11Y_DESCRIPTION_EQUALS_TEXT",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.ACCESSIBILITY,
        title = "contentDescription duplicates text",
        description = "contentDescription equal to android:text makes screen readers announce it twice.",
        rationale = "Accessibility defects exclude users who rely on screen readers, switch access or large text.",
        badExample = "android:text=\"Share\" android:contentDescription=\"Share\"",
        goodExample = "android:text=\"Share\"",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (tag in XmlScanner.tags(file.text)) {
            context.checkCancelled()
            if (tag.isEndTag) continue
            val text = tag.attrValue("text") ?: continue
            val description = tag.attrValue("contentDescription") ?: continue
            if (text == description) {
                context.report(
                    descriptor,
                    tag.span(file),
                    "contentDescription duplicates android:text",
                )
            }
        }
    }
}

/**
 * A nextFocus* attribute references an id that does not exist in this layout.
 */
public class A11yNextFocusMissingIdRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "a11y-next-focus-missing-id",
        code = "A11Y_NEXT_FOCUS_MISSING_ID",
        severity = severityOverride ?: Severity.ERROR,
        category = RuleCategory.ACCESSIBILITY,
        title = "nextFocus references missing id",
        description = "A nextFocus* attribute references an id that does not exist in this layout.",
        rationale = "Accessibility defects exclude users who rely on screen readers, switch access or large text.",
        badExample = "android:nextFocusDown=\"@id/missing\"",
        goodExample = "android:nextFocusDown=\"@id/existing\"",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val ids = XmlScanner.declaredIds(file.text).map { it.first }.toSet()
        for (tag in XmlScanner.tags(file.text)) {
            context.checkCancelled()
            if (tag.isEndTag) continue
            for (attrName in FOCUS_ATTRS) {
                val value = tag.attrValue(attrName) ?: continue
                val target = value.removePrefix("@id/").removePrefix("@+id/")
                if (target !in ids) {
                    context.report(
                        descriptor,
                        tag.span(file),
                        "$attrName references missing id \"$target\"",
                    )
                }
            }
        }
    }

    private companion object {
        val FOCUS_ATTRS: List<String> = listOf(
            "nextFocusDown",
            "nextFocusUp",
            "nextFocusLeft",
            "nextFocusRight",
            "nextFocusForward",
        )
    }
}

/**
 * WebView has no android:contentDescription summarizing the web content.
 */
public class A11yWebviewNoDescriptionRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "a11y-webview-no-description",
        code = "A11Y_WEBVIEW_NO_DESCRIPTION",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.ACCESSIBILITY,
        title = "WebView without contentDescription",
        description = "WebView has no android:contentDescription summarizing the web content.",
        rationale = "Accessibility defects exclude users who rely on screen readers, switch access or large text.",
        badExample = "<WebView />",
        goodExample = "<WebView android:contentDescription=\"@string/web_content\" />",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (tag in XmlScanner.tags(file.text)) {
            context.checkCancelled()
            if (tag.isEndTag || tag.localName != "WebView") continue
            if (tag.hasAttr("contentDescription")) continue
            val span = tag.span(file)
            val insertAt = tag.attributeInsertOffset
            val fix = QuickFix(
                title = "Add contentDescription",
                edits = listOf(
                    TextEdit(
                        file.span(insertAt, insertAt),
                        " android:contentDescription=\"@string/web_content\"",
                    ),
                ),
            )
            context.report(descriptor, span, "WebView is missing android:contentDescription", fix)
        }
    }
}

/**
 * Text at 20sp or larger that is not marked accessibilityHeading may be a missed heading.
 */
public class A11yHeadingNotMarkedRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "a11y-heading-not-marked",
        code = "A11Y_HEADING_NOT_MARKED",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.ACCESSIBILITY,
        title = "Large text not marked as heading",
        description = "Text at 20sp or larger that is not marked accessibilityHeading may be a missed heading.",
        rationale = "Accessibility defects exclude users who rely on screen readers, switch access or large text.",
        badExample = "android:textSize=\"24sp\"",
        goodExample = "android:textSize=\"24sp\" android:accessibilityHeading=\"true\"",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (tag in XmlScanner.tags(file.text)) {
            context.checkCancelled()
            if (tag.isEndTag ||
                tag.attrValue("accessibilityHeading") == "true"
            ) {
                continue
            }
            val value = tag.attrValue("textSize")
            val sp = value?.removeSuffix("sp")?.toFloatOrNull()
            if (value == null || sp == null) continue
            if (value.endsWith("sp") && sp >= 20f) {
                context.report(
                    descriptor,
                    tag.span(file),
                    "Large text (${sp}sp) is not marked as an accessibility heading",
                )
            }
        }
    }
}

/**
 * accessibilityLiveRegion=assertive interrupts the user; polite is usually enough.
 */
public class A11yLiveRegionAssertiveRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "a11y-live-region-assertive",
        code = "A11Y_LIVE_REGION_ASSERTIVE",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.ACCESSIBILITY,
        title = "Assertive live region",
        description = "accessibilityLiveRegion=assertive interrupts the user; polite is usually enough.",
        rationale = "Accessibility defects exclude users who rely on screen readers, switch access or large text.",
        badExample = "android:accessibilityLiveRegion=\"assertive\"",
        goodExample = "android:accessibilityLiveRegion=\"polite\"",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (tag in XmlScanner.tags(file.text)) {
            context.checkCancelled()
            if (tag.isEndTag) continue
            val attribute = tag.attr("accessibilityLiveRegion") ?: continue
            if (!VALUE_PATTERN.matches(attribute.value)) continue
            val span = file.span(attribute.valueStart, attribute.valueEnd)
            val fix = QuickFix(
                title = "Set accessibilityLiveRegion to polite",
                edits = listOf(TextEdit(span, "polite")),
            )
            context.report(descriptor, span, "Assertive live regions interrupt screen-reader users; prefer polite", fix)
        }
    }

    private companion object {
        val VALUE_PATTERN: Regex = Regex("assertive")
    }
}

/**
 * screenReaderFocusable=true without text or contentDescription creates a silent focus stop.
 */
public class A11yScreenReaderFocusableNoLabelRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "a11y-screen-reader-focusable-no-label",
        code = "A11Y_SCREEN_READER_FOCUSABLE_NO_LABEL",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.ACCESSIBILITY,
        title = "screenReaderFocusable without label",
        description = "screenReaderFocusable=true without text or contentDescription creates a silent focus stop.",
        rationale = "Accessibility defects exclude users who rely on screen readers, switch access or large text.",
        badExample = "android:screenReaderFocusable=\"true\"",
        goodExample = "android:screenReaderFocusable=\"true\" android:contentDescription=\"@string/summary\"",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (tag in XmlScanner.tags(file.text)) {
            context.checkCancelled()
            if (tag.isEndTag) continue
            if (tag.attrValue("screenReaderFocusable") != "true") continue
            if (tag.hasAttr("contentDescription") || tag.hasAttr("text")) continue
            context.report(
                descriptor,
                tag.span(file),
                "screenReaderFocusable ${tag.localName} has no accessible name",
            )
        }
    }
}

/**
 * contentDescription is a literal string instead of a @string resource, so it cannot be translated.
 */
public class A11yHardcodedDescriptionRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "a11y-hardcoded-description",
        code = "A11Y_HARDCODED_DESCRIPTION",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.ACCESSIBILITY,
        title = "Hardcoded contentDescription",
        description = "contentDescription is a literal string instead of a @string resource, " +
            "so it cannot be translated.",
        rationale = "Accessibility defects exclude users who rely on screen readers, switch access or large text.",
        badExample = "android:contentDescription=\"Share\"",
        goodExample = "android:contentDescription=\"@string/share\"",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (tag in XmlScanner.tags(file.text)) {
            context.checkCancelled()
            if (tag.isEndTag) continue
            val attribute = tag.attr("contentDescription") ?: continue
            if (!VALUE_PATTERN.matches(attribute.value)) continue
            val span = file.span(attribute.valueStart, attribute.valueEnd)
            context.report(descriptor, span, "contentDescription should come from a @string resource")
        }
    }

    private companion object {
        val VALUE_PATTERN: Regex = Regex("(?!@).+")
    }
}

/**
 * VideoView has no android:contentDescription describing the video.
 */
public class A11yVideoNoDescriptionRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "a11y-video-no-description",
        code = "A11Y_VIDEO_NO_DESCRIPTION",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.ACCESSIBILITY,
        title = "VideoView without contentDescription",
        description = "VideoView has no android:contentDescription describing the video.",
        rationale = "Accessibility defects exclude users who rely on screen readers, switch access or large text.",
        badExample = "<VideoView />",
        goodExample = "<VideoView android:contentDescription=\"@string/video\" />",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (tag in XmlScanner.tags(file.text)) {
            context.checkCancelled()
            if (tag.isEndTag || tag.localName != "VideoView") continue
            if (tag.hasAttr("contentDescription")) continue
            val span = tag.span(file)
            val insertAt = tag.attributeInsertOffset
            val fix = QuickFix(
                title = "Add contentDescription",
                edits = listOf(
                    TextEdit(
                        file.span(insertAt, insertAt),
                        " android:contentDescription=\"@string/video\"",
                    ),
                ),
            )
            context.report(descriptor, span, "VideoView is missing android:contentDescription", fix)
        }
    }
}

/**
 * All accessibility (XML) rules in this file.
 */
public fun accessibilityXmlRules(): List<ExpansionRule> = listOf(
    A11yImageNoDescriptionRule(),
    A11yImageButtonNoDescriptionRule(),
    A11yTextSizeDpRule(),
    A11yTouchTargetTooSmallRule(),
    A11yTextTooSmallRule(),
    A11yClickableNoLabelRule(),
    A11yRedundantDescriptionRule(),
    A11yDescriptionTrailingPeriodRule(),
    A11yEditTextNoHintRule(),
    A11yCheckableNoTextRule(),
    A11ySeekbarNoDescriptionRule(),
    A11yProgressNoDescriptionRule(),
    A11yFocusableNoDescriptionRule(),
    A11yImportantNoOnClickableRule(),
    A11yLowAlphaTextRule(),
    A11yDuplicateDescriptionRule(),
    A11yDescriptionEqualsTextRule(),
    A11yNextFocusMissingIdRule(),
    A11yWebviewNoDescriptionRule(),
    A11yHeadingNotMarkedRule(),
    A11yLiveRegionAssertiveRule(),
    A11yScreenReaderFocusableNoLabelRule(),
    A11yHardcodedDescriptionRule(),
    A11yVideoNoDescriptionRule(),
)
