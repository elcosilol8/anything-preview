package dev.rotalexdev.anything.preview.frontend.xaml

import dev.rotalexdev.anything.preview.unified.ir.PropValue

/**
 * Literal attributes that land in typed props: enums (orientation,
 * alignments, dock, visibility), text-ish strings, font size, checked and
 * enabled state, slider numbers and grid positions. Anything else is
 * preserved with an inferred type, so no attribute is silently dropped.
 */
internal fun XamlConverter.applyPropAttribute(draft: NodeDraft, attribute: XamlAttribute, value: String) {
    when (attribute.name) {
        "Orientation" -> applyEnum(draft, attribute, value, ORIENTATIONS, "Orientation")
        "HorizontalAlignment" ->
            applyEnum(draft, attribute, value, HORIZONTAL_ALIGNMENTS, "HorizontalAlignment")
        "VerticalAlignment" ->
            applyEnum(draft, attribute, value, VERTICAL_ALIGNMENTS, "VerticalAlignment")
        "HorizontalContentAlignment" ->
            applyEnum(draft, attribute, value, HORIZONTAL_ALIGNMENTS, "HorizontalAlignment")
        "VerticalContentAlignment" ->
            applyEnum(draft, attribute, value, VERTICAL_ALIGNMENTS, "VerticalAlignment")
        "DockPanel.Dock" -> applyEnum(draft, attribute, value, DOCKS, "Dock")
        "Visibility" -> applyVisibility(draft, attribute, value)
        "Text", "Content", "Header", "Title", "PlaceholderText", "Watermark",
        "Source", "FontFamily", "FontWeight", "FontStyle", "GroupName", "ToolTip",
        "ToolTipService.ToolTip",
        -> draft.props[propKey(attribute.name)] = PropValue.Str(value)
        "FontSize" -> applyFontSize(draft, attribute, value)
        "IsChecked", "IsOn" -> applyChecked(draft, attribute, value)
        "IsEnabled" -> applyEnabled(draft, attribute, value)
        "Value", "Minimum", "Maximum" -> applyNumberProp(draft, attribute, value)
        "Grid.Row", "Grid.Column", "Grid.RowSpan", "Grid.ColumnSpan" ->
            applyGridPosition(draft, attribute, value)
        else -> draft.props[propKey(attribute.name)] = inferPropValue(value)
    }
}

internal fun XamlConverter.applyEnum(
    draft: NodeDraft,
    attribute: XamlAttribute,
    value: String,
    allowed: Set<String>,
    type: String,
) {
    val canonical = allowed.firstOrNull { it.equals(value.trim(), ignoreCase = true) }
    if (canonical == null) {
        invalidValue(attribute, "expected one of ${allowed.joinToString()}")
        draft.props[propKey(attribute.name)] = PropValue.Str(value)
        return
    }
    draft.props[propKey(attribute.name)] = PropValue.EnumVal(type, canonical)
}

internal fun XamlConverter.applyVisibility(draft: NodeDraft, attribute: XamlAttribute, value: String) {
    val canonical = VISIBILITIES.firstOrNull { it.equals(value.trim(), ignoreCase = true) }
    if (canonical == null) {
        invalidValue(attribute, "expected one of ${VISIBILITIES.joinToString()}")
        draft.props["visibility"] = PropValue.Str(value)
        return
    }
    draft.props["visibility"] = PropValue.EnumVal("Visibility", canonical)
    draft.props["visible"] = PropValue.Bool(canonical == "Visible")
}

internal fun XamlConverter.applyFontSize(draft: NodeDraft, attribute: XamlAttribute, value: String) {
    val number = parseXamlNumber(value)
    if (number == null || number <= 0.0) {
        invalidValue(attribute, "expected a positive number")
        draft.props["fontSize"] = PropValue.Str(value)
        return
    }
    draft.props["fontSize"] = fontSizeDim(number)
}

internal fun XamlConverter.applyChecked(draft: NodeDraft, attribute: XamlAttribute, value: String) {
    // IsChecked is nullable in XAML: the literal {x:Null} arrives as markup,
    // but some dialects write an empty value for the indeterminate state.
    if (value.isBlank()) {
        draft.props["checked"] = PropValue.Null
        return
    }
    val checked = parseXamlBoolean(value)
    if (checked == null) {
        invalidValue(attribute, "expected True or False")
        draft.props["checked"] = PropValue.Str(value)
        return
    }
    draft.checked = checked
    draft.props["checked"] = PropValue.Bool(checked)
}

internal fun XamlConverter.applyEnabled(draft: NodeDraft, attribute: XamlAttribute, value: String) {
    val enabled = parseXamlBoolean(value)
    if (enabled == null) {
        invalidValue(attribute, "expected True or False")
        draft.props["isEnabled"] = PropValue.Str(value)
        return
    }
    draft.disabled = !enabled
    draft.props["isEnabled"] = PropValue.Bool(enabled)
}

internal fun XamlConverter.applyNumberProp(draft: NodeDraft, attribute: XamlAttribute, value: String) {
    val number = parseXamlNumber(value)
    if (number == null) {
        invalidValue(attribute, "expected a number")
        draft.props[propKey(attribute.name)] = PropValue.Str(value)
        return
    }
    draft.props[propKey(attribute.name)] = PropValue.Num(number)
}

internal fun XamlConverter.applyGridPosition(draft: NodeDraft, attribute: XamlAttribute, value: String) {
    val number = parseXamlNumber(value)?.takeIf { it % 1.0 == 0.0 && it >= 0.0 }
    if (number == null) {
        invalidValue(attribute, "expected a non-negative integer")
        draft.props[propKey(attribute.name)] = PropValue.Str(value)
        return
    }
    draft.props[propKey(attribute.name)] = PropValue.Num(number)
}

internal val ORIENTATIONS: Set<String> = setOf("Vertical", "Horizontal")
internal val HORIZONTAL_ALIGNMENTS: Set<String> = setOf("Left", "Center", "Right", "Stretch")
internal val VERTICAL_ALIGNMENTS: Set<String> = setOf("Top", "Center", "Bottom", "Stretch")
internal val DOCKS: Set<String> = setOf("Left", "Top", "Right", "Bottom")
internal val VISIBILITIES: Set<String> = setOf("Visible", "Hidden", "Collapsed")
