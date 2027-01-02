package dev.rotalexdev.anything.preview.frontend.html

import dev.rotalexdev.anything.preview.unified.ir.DimUnit
import dev.rotalexdev.anything.preview.unified.ir.PropValue

/**
 * Containment, container-query and remaining text/3D properties as
 * typed props, validated against their grammars so an unreadable value
 * warns (`html.invalid-value`) and stays raw: `contain` as the expanded
 * list of containment enums (`strict`/`content` expand to their
 * longhand sets), `content-visibility`/`container-type`/`text-justify`/
 * `transform-style`/`backface-visibility` as keyword enums,
 * `text-size-adjust` as an enum or a percentage number, and
 * `perspective` as a dp Dim or `none`. `container-name` and the
 * `container` shorthand are interpreted the same way but sit outside
 * the [CssDenominator] (see [EXTRA_INTERPRETED_CSS_PROPERTIES]), so
 * they do not inflate the counted surface. The `container` family
 * applies in declaration order, so the shorthand resets name and type
 * and a later longhand wins its component.
 *
 * The container family is consumed here, not at paint:
 * `container-type: size`/`inline-size` (with `container-name`)
 * establishes the query container `@container` rules evaluate
 * against, with size containment collapsing a content-sized axis to
 * zero when the converter computes that container's size (see
 * [withContainerContext] and [CssConditional] for the supported
 * query surface and its declared approximations). The renderer does
 * not consume the rest yet: no containment layout beyond that, no
 * justification adjustment and no 3D flattening or perspective
 * projection happen at paint. They are interpreted IR a layout/paint
 * surface can read, not a claim that the effects render.
 * `all` is the exception: it is resolved in [applyCss] itself (see
 * [ALL_KEYWORDS]), because it resets the other declarations.
 */
internal fun HtmlConverter.applyContainCss(
    draft: NodeDraft,
    declarations: Map<String, String>,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    applyContain(draft, take, invalid)
    applyKeywordEnum(draft, take, invalid, "content-visibility", "ContentVisibility", CONTENT_VISIBILITY_KEYWORDS)
    applyContainerFamily(draft, declarations, take, invalid)
    applyKeywordEnum(draft, take, invalid, "text-justify", "TextJustify", TEXT_JUSTIFY_KEYWORDS)
    applyTextSizeAdjust(draft, take, invalid)
    applyKeywordEnum(draft, take, invalid, "transform-style", "TransformStyle", TRANSFORM_STYLE_KEYWORDS)
    applyPerspective(draft, take, invalid)
    applyKeywordEnum(draft, take, invalid, "backface-visibility", "BackfaceVisibility", BACKFACE_KEYWORDS)
}

/** CSS-wide keywords `all` accepts; the reset itself lives in [applyCss]. */
internal val ALL_KEYWORDS: Map<String, String> =
    keywordMap("initial", "inherit", "unset", "revert", "revert-layer")

internal val CONTENT_VISIBILITY_KEYWORDS: Map<String, String> = keywordMap("visible", "hidden", "auto")

internal val CONTAINER_TYPE_KEYWORDS: Map<String, String> = keywordMap("normal", "size", "inline-size")

internal val TEXT_JUSTIFY_KEYWORDS: Map<String, String> =
    keywordMap("auto", "inter-word", "inter-character", "none")

internal val TRANSFORM_STYLE_KEYWORDS: Map<String, String> =
    mapOf("flat" to "Flat", "preserve-3d" to "Preserve3d")

internal val BACKFACE_KEYWORDS: Map<String, String> = keywordMap("visible", "hidden")

/** Containment components in canonical order; `size`/`inline-size` exclude each other. */
internal val CONTAIN_COMPONENTS: List<String> = listOf("size", "inline-size", "layout", "style", "paint")

/**
 * `contain`: `none`, `strict` (= size layout style paint) and
 * `content` (= layout style paint) stand alone; otherwise a
 * combination of the components with no repeats and never both
 * `size` and `inline-size`. Lands expanded, in canonical order.
 */
internal fun applyContain(draft: NodeDraft, take: (String) -> String?, invalid: (String, String, String) -> Unit) {
    take("contain")?.let { value ->
        val tokens = value.trim().lowercase().split(WHITESPACE_RUN).filter { it.isNotEmpty() }
        val expanded = expandContain(tokens)
        if (expanded == null) {
            invalid(
                "contain",
                value,
                "none, strict, content, or a combination of size, inline-size, layout, style and paint",
            )
        } else {
            draft.props["contain"] =
                PropValue.ListVal(expanded.map { PropValue.EnumVal("Contain", pascalCase(it)) })
        }
    }
}

private fun expandContain(tokens: List<String>): List<String>? = when {
    tokens == listOf("none") -> tokens
    tokens == listOf("strict") -> listOf("size", "layout", "style", "paint")
    tokens == listOf("content") -> listOf("layout", "style", "paint")
    tokens.isEmpty() || tokens.any { it !in CONTAIN_COMPONENTS } -> null
    tokens.toSet().size != tokens.size -> null
    "size" in tokens && "inline-size" in tokens -> null
    else -> CONTAIN_COMPONENTS.filter { it in tokens }
}

/**
 * The `container` family in declaration order: `container-name`
 * (a list of custom idents, or `none`), `container-type`, and the
 * `container` shorthand (`<name> [ / <type> ]`, resetting both
 * components, type defaulting to `normal`).
 */
internal fun applyContainerFamily(
    draft: NodeDraft,
    declarations: Map<String, String>,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    for ((property, value) in declarations) {
        if (property !in CONTAINER_PROPERTIES) continue
        if (take(property) == null) continue
        when (property) {
            "container-name" -> applyContainerName(draft, value, invalid)
            "container-type" -> applyContainerType(draft, value, invalid)
            else -> applyContainerShorthand(draft, value, invalid)
        }
    }
}

internal val CONTAINER_PROPERTIES: Set<String> = setOf("container", "container-name", "container-type")

private fun applyContainerName(draft: NodeDraft, value: String, invalid: (String, String, String) -> Unit) {
    val names = parseContainerNames(value)
    if (names == null) {
        invalid("container-name", value, "none or a list of custom idents")
    } else {
        draft.props["containerName"] = names
    }
}

private fun applyContainerType(draft: NodeDraft, value: String, invalid: (String, String, String) -> Unit) {
    val entry = CONTAINER_TYPE_KEYWORDS[value.trim().lowercase()]
    if (entry == null) {
        invalid("container-type", value, "one of ${CONTAINER_TYPE_KEYWORDS.keys.joinToString(", ")}")
    } else {
        draft.props["containerType"] = PropValue.EnumVal("ContainerType", entry)
    }
}

private fun applyContainerShorthand(draft: NodeDraft, value: String, invalid: (String, String, String) -> Unit) {
    val parts = value.split('/').map { it.trim() }
    val names = parts.firstOrNull()?.let { parseContainerNames(it) }
    val type = if (parts.size == 2) CONTAINER_TYPE_KEYWORDS[parts[1].lowercase()] else "Normal"
    if (parts.size !in 1..2 || names == null || type == null) {
        invalid("container", value, "<container-name> [ / <container-type> ]")
    } else {
        draft.props["containerName"] = names
        draft.props["containerType"] = PropValue.EnumVal("ContainerType", type)
    }
}

/** `none` as an enum, otherwise the declared idents (case preserved). */
private fun parseContainerNames(value: String): PropValue? {
    val tokens = value.trim().split(WHITESPACE_RUN).filter { it.isNotEmpty() }
    return when {
        tokens == listOf("none") -> PropValue.EnumVal("ContainerName", "None")
        tokens.isEmpty() || tokens.any { !isCustomIdent(it) } -> null
        else -> PropValue.ListVal(tokens.map { PropValue.Str(it) })
    }
}

/** A CSS custom ident: ident-shaped and not a reserved keyword. */
internal fun isCustomIdent(token: String): Boolean =
    CUSTOM_IDENT_PATTERN.matches(token) && token.lowercase() !in RESERVED_IDENTS

internal val CUSTOM_IDENT_PATTERN: Regex = Regex("""-{0,2}[a-zA-Z_][a-zA-Z0-9_-]*""")

internal val RESERVED_IDENTS: Set<String> =
    setOf("none", "default", "initial", "inherit", "unset", "revert", "revert-layer")

/** `text-size-adjust`: `auto`/`none` enum, or the percentage as a number. */
internal fun applyTextSizeAdjust(
    draft: NodeDraft,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    take("text-size-adjust")?.let { value ->
        val text = value.trim().lowercase()
        val percent = if (text.endsWith("%")) parseCssNumber(text.dropLast(1)) else null
        when {
            text == "auto" || text == "none" ->
                draft.props["textSizeAdjust"] = PropValue.EnumVal("TextSizeAdjust", pascalCase(text))
            percent != null && percent >= 0.0 ->
                draft.props["textSizeAdjust"] = PropValue.Num(percent)
            else -> invalid("text-size-adjust", value, "auto, none or a non-negative percentage")
        }
    }
}

/** `perspective`: `none` enum or a non-negative length as a dp Dim. */
internal fun HtmlConverter.applyPerspective(
    draft: NodeDraft,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    take("perspective")?.let { value ->
        val text = value.trim().lowercase()
        val dp = if (text.endsWith("%")) {
            null
        } else {
            cssLengthDp(text, viewport, fontSizeDp = draft.fontSizeDp)?.takeIf { it >= 0.0 }
        }
        when {
            text == "none" -> draft.props["perspective"] = PropValue.EnumVal("Perspective", "None")
            dp != null -> draft.props["perspective"] = PropValue.Dim(dp, DimUnit.DP)
            else -> invalid("perspective", value, "none or a non-negative length")
        }
    }
}
