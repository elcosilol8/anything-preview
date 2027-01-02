package dev.rotalexdev.anything.preview.frontend.html

import dev.rotalexdev.anything.preview.unified.ir.PropValue

/*
 * `@keyframes` resolution: when an element's `animationName` names a
 * collected [CssKeyframesRule], the rule's blocks merge by offset
 * (later declarations win per property, as in CSS) and convert to
 * the typed `animationKeyframes` prop the renderer samples (see
 * NodeProps.kt in preview-render for the vocabulary). Conversion is
 * per element because relative lengths resolve against the element's
 * font size and `var()` against its custom properties.
 *
 * Animatable here: opacity, transform (plus the individual
 * translate/rotate/scale properties, composed in CSS order),
 * background-color (and a color-only `background`), color, width/
 * height and the min/max sizes, the positioning offsets and
 * `inset`, font-size, letter-spacing, border-radius (single
 * length), visibility and z-index. Any other declaration in a
 * keyframe is declared once per evaluation with
 * `html.css-keyframe-property-unsupported` and does not animate;
 * `animation-*` declarations other than `animation-timing-function`
 * are ignored inside keyframes, as CSS Animations requires. A name
 * with no `@keyframes` rule is a valid no-op and attaches nothing.
 * Limits: `font-size` percentages/em resolve against the element's
 * own font size, not its parent's; custom properties do not
 * animate.
 */

/**
 * Attaches resolved keyframes for the draft's declared animation
 * names. Runs after the animation family so `animationName` is
 * final; [declarations] supplies the element's custom properties.
 */
internal fun HtmlConverter.attachAnimationKeyframes(draft: NodeDraft, declarations: Map<String, String>) {
    val names = (draft.props["animationName"] as? PropValue.ListVal)?.items
        ?.mapNotNull { (it as? PropValue.Str)?.value }
        .orEmpty()
    if (names.isEmpty()) return
    val customProperties = declarations.filterKeys { it.startsWith("--") }
    val resolved = LinkedHashMap<String, PropValue>()
    for (name in names) {
        if (name == "none" || name in resolved) continue
        val rule = keyframes[name] ?: continue
        resolved[name] = PropValue.ListVal(keyframeFrames(draft, rule, customProperties))
    }
    if (resolved.isNotEmpty()) {
        draft.props["animationKeyframes"] = PropValue.MapVal(resolved)
    }
}

/** One rule's frames as typed maps, merged by offset and sorted. */
private fun HtmlConverter.keyframeFrames(
    draft: NodeDraft,
    rule: CssKeyframesRule,
    customProperties: Map<String, String>,
): List<PropValue> {
    val propsByOffset = LinkedHashMap<Double, LinkedHashMap<String, PropValue>>()
    val timingByOffset = LinkedHashMap<Double, PropValue>()
    for (block in rule.blocks) {
        val converted = convertKeyframeBlock(draft, block, customProperties)
        for (offset in block.offsets) {
            propsByOffset.getOrPut(offset) { LinkedHashMap() }.putAll(converted.props)
            converted.timing?.let { timingByOffset[offset] = it }
        }
    }
    return propsByOffset.entries.sortedBy { it.key }.map { (offset, props) ->
        val frame = LinkedHashMap<String, PropValue>()
        frame["offset"] = PropValue.Num(offset)
        timingByOffset[offset]?.let { frame["timingFunction"] = it }
        frame["props"] = PropValue.MapVal(props)
        PropValue.MapVal(frame)
    }
}

/** One block's converted declarations plus its segment timing function. */
private class ConvertedBlock(val props: Map<String, PropValue>, val timing: PropValue?)

private fun HtmlConverter.convertKeyframeBlock(
    draft: NodeDraft,
    block: CssKeyframeBlock,
    customProperties: Map<String, String>,
): ConvertedBlock {
    val props = LinkedHashMap<String, PropValue>()
    var timing: PropValue? = null
    val individual = LinkedHashMap<String, PropValue.MapVal>()
    var transformList: List<PropValue.MapVal>? = null
    for (declaration in block.declarations) {
        val value = substituteVars(declaration.value, customProperties)
        if (value == null) {
            sink.warning(
                code = "html.css-unresolved-var",
                message = "CSS value '${declaration.value}' for '${declaration.property}' " +
                    "inside @keyframes uses an unresolved var(); dropped",
                span = draft.element.span,
            )
            continue
        }
        when (declaration.property) {
            "animation-timing-function" -> {
                val easing = parseEasing(value)
                if (easing == null) {
                    warnInvalidKeyframeValue(draft, declaration.property, value, "an easing function")
                } else {
                    timing = easing
                }
            }
            "transform" -> {
                val parsed = parseTransformList(value, draft)
                if (parsed == null) {
                    warnInvalidKeyframeValue(draft, declaration.property, value, "a transform list")
                } else {
                    transformList = parsed
                }
            }
            "translate", "rotate", "scale" -> {
                val function = parseIndividualTransform(declaration.property, value, draft)
                when {
                    function != null -> individual[declaration.property] = function
                    value.trim().lowercase() == "none" -> individual.remove(declaration.property)
                    else -> warnInvalidKeyframeValue(
                        draft,
                        declaration.property,
                        value,
                        "the individual transform value",
                    )
                }
            }
            else -> convertKeyframeDeclaration(draft, declaration.property, value)
                ?.let { props.putAll(it) }
        }
    }
    // Individual properties compose before the transform list, the
    // same order the element's own transform prop uses.
    val orderedIndividual = listOf("translate", "rotate", "scale")
        .mapNotNull { individual[it] }
    if (orderedIndividual.isNotEmpty() || transformList != null) {
        props["transform"] = PropValue.ListVal(orderedIndividual + transformList.orEmpty())
    }
    return ConvertedBlock(props, timing)
}

private fun HtmlConverter.warnInvalidKeyframeValue(
    draft: NodeDraft,
    property: String,
    value: String,
    expected: String,
) {
    sink.warning(
        code = "html.invalid-value",
        message = "invalid CSS value '$value' for '$property' inside @keyframes: " +
            "expected $expected; declaration dropped",
        span = draft.element.span,
    )
}

internal fun HtmlConverter.warnUnsupportedKeyframeProperty(draft: NodeDraft, property: String) {
    if (!warnedKeyframeProperties.add(property)) return
    sink.warning(
        code = "html.css-keyframe-property-unsupported",
        message = "CSS property '$property' inside @keyframes is not animated; " +
            "the declaration does not paint",
        span = draft.element.span,
    )
}
