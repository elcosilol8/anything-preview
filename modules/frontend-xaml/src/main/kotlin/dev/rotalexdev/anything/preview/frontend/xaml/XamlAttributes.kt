package dev.rotalexdev.anything.preview.frontend.xaml

import dev.rotalexdev.anything.preview.unified.ir.DimUnit
import dev.rotalexdev.anything.preview.unified.ir.PropValue
import dev.rotalexdev.anything.preview.unified.ir.SizeSpec

/**
 * Literal (non-markup-extension) attribute values. Known attributes are
 * typed into style/props/semantics; anything else is preserved as a prop
 * with an inferred type, so no attribute is silently dropped. A known
 * attribute with an unreadable value warns and keeps the raw string.
 */
internal fun XamlConverter.applyLiteral(draft: NodeDraft, attribute: XamlAttribute, value: String) {
    if (applyIdentityAttribute(draft, attribute, value)) return
    if (applyStyleAttribute(draft, attribute, value)) return
    applyPropAttribute(draft, attribute, value)
}

/** Identity/semantics attributes: name, automation id and label. */
private fun applyIdentityAttribute(draft: NodeDraft, attribute: XamlAttribute, value: String): Boolean {
    when (attribute.name) {
        "x:Name", "Name" -> draft.id = value.trim().takeIf { it.isNotEmpty() }
        "AutomationProperties.AutomationId" -> draft.testTag = value.trim()
        "AutomationProperties.Name" -> draft.label = value
        else -> return false
    }
    return true
}

/** Attributes that land in `Style` (size, spacing, brushes, opacity). */
private fun XamlConverter.applyStyleAttribute(draft: NodeDraft, attribute: XamlAttribute, value: String): Boolean {
    when (attribute.name) {
        "Width", "Height" -> applySize(draft, attribute, value)
        "MinWidth", "MaxWidth", "MinHeight", "MaxHeight", "Canvas.Left", "Canvas.Top" ->
            applyDimProp(draft, attribute, value)
        "Margin", "Padding" -> applyThickness(draft, attribute, value)
        "Background", "Foreground", "BorderBrush", "Fill", "Stroke" ->
            applyColor(draft, attribute, value)
        "BorderThickness" -> applyBorderThickness(draft, attribute, value)
        "CornerRadius" -> applyCornerRadius(draft, attribute, value)
        "Opacity" -> applyOpacity(draft, attribute, value)
        else -> return false
    }
    return true
}

private fun XamlConverter.applySize(draft: NodeDraft, attribute: XamlAttribute, value: String) {
    val text = value.trim()
    if (text.equals("Auto", ignoreCase = true)) {
        if (attribute.name == "Width") draft.width = SizeSpec.Wrap else draft.height = SizeSpec.Wrap
        return
    }
    val number = parseXamlNumber(text)
    if (number == null || number < 0.0) {
        invalidValue(attribute, "expected a non-negative number or Auto")
        draft.props[propKey(attribute.name)] = PropValue.Str(value)
        return
    }
    setSize(draft, attribute.name, number)
}

private fun XamlConverter.applyDimProp(draft: NodeDraft, attribute: XamlAttribute, value: String) {
    val number = parseXamlNumber(value)
    if (number == null) {
        invalidValue(attribute, "expected a number")
        draft.props[propKey(attribute.name)] = PropValue.Str(value)
        return
    }
    draft.props[propKey(attribute.name)] = PropValue.Dim(number, DimUnit.DP)
}

private fun XamlConverter.applyThickness(draft: NodeDraft, attribute: XamlAttribute, value: String) {
    val thickness = parseThickness(value)
    if (thickness == null) {
        invalidValue(attribute, "expected 1, 2 or 4 numbers")
        draft.props[propKey(attribute.name)] = PropValue.Str(value)
        return
    }
    if (attribute.name == "Margin") draft.margin = thickness else draft.padding = thickness
}

private fun XamlConverter.applyColor(draft: NodeDraft, attribute: XamlAttribute, value: String) {
    val color = parseXamlColor(value)
    if (color == null) {
        invalidValue(attribute, "expected a hex or named color")
        draft.props[propKey(attribute.name)] = PropValue.Str(value)
        return
    }
    setColor(draft, attribute.name, color)
    if (attribute.name == "Fill" || attribute.name == "Stroke") {
        draft.props[propKey(attribute.name)] = color
    }
}

private fun XamlConverter.applyBorderThickness(draft: NodeDraft, attribute: XamlAttribute, value: String) {
    val thickness = parseThickness(value)
    if (thickness == null) {
        invalidValue(attribute, "expected 1, 2 or 4 numbers")
        draft.props[propKey(attribute.name)] = PropValue.Str(value)
        return
    }
    draft.borderThickness = thickness
}

private fun XamlConverter.applyCornerRadius(draft: NodeDraft, attribute: XamlAttribute, value: String) {
    val radius = parseThickness(value)
    if (radius == null) {
        invalidValue(attribute, "expected 1, 2 or 4 numbers")
        draft.props[propKey(attribute.name)] = PropValue.Str(value)
        return
    }
    draft.cornerRadius = radius.left
    draft.props["cornerRadius"] = PropValue.ListVal(
        listOf(radius.left, radius.top, radius.right, radius.bottom)
            .map { PropValue.Num(it) },
    )
}

private fun XamlConverter.applyOpacity(draft: NodeDraft, attribute: XamlAttribute, value: String) {
    val number = parseXamlNumber(value)
    if (number == null || number !in 0.0..1.0) {
        invalidValue(attribute, "expected a number in 0..1")
        draft.props["opacity"] = PropValue.Str(value)
        return
    }
    draft.alpha = number.toFloat()
}
