package dev.rotalexdev.anything.preview.frontend.html

import dev.rotalexdev.anything.preview.unified.ir.DimUnit
import dev.rotalexdev.anything.preview.unified.ir.PropValue

/**
 * The `font` shorthand and the inherited font/text properties
 * (`font-variant`, `font-stretch`, `font-feature-settings`,
 * `font-variation-settings`, `text-rendering`, `writing-mode`) as
 * typed values, so each changes the IR beyond a verbatim string: the
 * shorthand decomposes into style/variant/weight/stretch/size/
 * line-height/family (resetting the components it omits, like CSS),
 * `font-stretch` keywords normalize to their percentage
 * (`condensed` → 75), feature/variation settings become tag-to-number
 * maps (`'liga' 0`, `'wght' 700`), and the keyword properties become
 * enums. Longhands win over the shorthand (the cascade map keeps no
 * source order, the house convention). The renderer does not consume
 * variant/stretch/feature/variation/text-rendering yet, and layout is
 * horizontal-only, so a vertical `writing-mode` is declared
 * (`writingMode` enum plus `writingModeVertical`) without rotating
 * the layout — an unreadable value warns and stays raw.
 */
internal data class FontShorthand(
    val style: String?,
    val variantCaps: String?,
    val weight: Int?,
    val stretchPercent: Double?,
    val sizeDp: Double,
    val lineHeight: Double?,
    val families: List<String>,
)

internal val FONT_STRETCH_KEYWORDS: Map<String, Double> = mapOf(
    "ultra-condensed" to 50.0,
    "extra-condensed" to 62.5,
    "condensed" to 75.0,
    "semi-condensed" to 87.5,
    "normal" to 100.0,
    "semi-expanded" to 112.5,
    "expanded" to 125.0,
    "extra-expanded" to 150.0,
    "ultra-expanded" to 200.0,
)

internal val FONT_VARIANT_CAPS: Set<String> = setOf(
    "small-caps",
    "all-small-caps",
    "petite-caps",
    "all-petite-caps",
    "unicase",
    "titling-caps",
)

internal val FONT_SYSTEM_KEYWORDS: Set<String> = setOf(
    "caption",
    "icon",
    "menu",
    "message-box",
    "small-caption",
    "status-bar",
)

/** The font components one element resolves to, shorthand included. */
internal data class ResolvedFont(
    val shorthand: FontShorthand?,
    val family: String?,
    val weight: Int?,
    val style: String?,
    val variant: List<String>?,
    val stretchPercent: Double?,
    val featureSettings: Map<String, Double>?,
    val variationSettings: Map<String, Double>?,
    val textRendering: String?,
    val writingMode: String?,
)

/**
 * Resolves the `font` shorthand plus the font longhands against the
 * inherited values: the shorthand decomposes into the same components
 * the longhands declare (resetting the ones it omits), a longhand
 * present beside it wins, and a system-font keyword lands as a
 * declared enum with no invented metrics.
 */
internal fun HtmlConverter.resolveFont(
    draft: NodeDraft,
    inherited: InheritedStyle,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
): ResolvedFont {
    var shorthand: FontShorthand? = null
    take("font")?.let { value ->
        val system = value.trim().lowercase()
        if (system in FONT_SYSTEM_KEYWORDS) {
            draft.props["fontSystem"] = PropValue.EnumVal("FontSystem", pascalCase(system))
        } else {
            val parsed = parseFontShorthand(value, inherited.fontSizeDp ?: BASE_FONT_DP)
            if (parsed == null) {
                invalid("font", value, "[style] [variant] [weight] [stretch] size[/line-height] family")
            } else {
                shorthand = parsed
            }
        }
    }
    val font = shorthand
    var family = font?.families?.firstOrNull() ?: inherited.fontFamily
    var familyDeclared = false
    take("font-family")?.let { value ->
        familyDeclared = true
        family = value.split(',').first().trim().trim('"', '\'').ifEmpty { null }
    }
    if (font != null && !familyDeclared) {
        draft.props["fontFamilyList"] = PropValue.ListVal(font.families.map { PropValue.Str(it) })
    }
    val weight = declaredFontWeight(
        if (font != null) inherited.copy(fontWeight = font.weight ?: 400) else inherited,
        take,
        invalid,
    )
    var style = if (font != null) font.style ?: "normal" else inherited.fontStyle
    take("font-style")?.let { style = it.trim().lowercase() }
    return ResolvedFont(
        shorthand = font,
        family = family,
        weight = weight,
        style = style,
        variant = declaredFontVariant(
            if (font != null) null else inherited.fontVariant,
            font?.variantCaps,
            take,
            invalid,
        ),
        stretchPercent = declaredFontStretch(
            if (font != null) font.stretchPercent ?: 100.0 else inherited.fontStretchPercent,
            null,
            take,
            invalid,
        ),
        featureSettings = declaredFontSettings(
            inherited.fontFeatureSettings,
            "font-feature-settings",
            true,
            take,
            invalid,
        ),
        variationSettings = declaredFontSettings(
            inherited.fontVariationSettings,
            "font-variation-settings",
            false,
            take,
            invalid,
        ),
        textRendering = declaredEnumEntry(
            inherited.textRendering,
            "text-rendering",
            TEXT_RENDERING_KEYWORDS,
            take,
            invalid,
        ),
        writingMode = declaredEnumEntry(
            inherited.writingMode,
            "writing-mode",
            WRITING_MODE_KEYWORDS,
            take,
            invalid,
        ),
    )
}

/**
 * Parses `font: [style] [variant] [weight] [stretch] size[/line-height]
 * family[, …]`. The size is required and the family list must follow
 * it; a system-font keyword alone is not a shorthand here (it lands
 * through [applyFontSystem] instead, with no invented metrics).
 */
internal fun HtmlConverter.parseFontShorthand(value: String, parentFontSizeDp: Double): FontShorthand? {
    val tokens = splitValueTokens(value.trim())
    if (tokens.isEmpty()) return null
    var style: String? = null
    var variantCaps: String? = null
    var weight: Int? = null
    var stretch: Double? = null
    var index = 0
    var sizeDp: Double? = null
    var lineHeight: Double? = null
    while (index < tokens.size && sizeDp == null) {
        val token = tokens[index]
        val lower = token.lowercase()
        val sizePart = lower.substringBefore('/')
        val parsedSize = fontSizeDp(sizePart, parentFontSizeDp)?.takeIf { it > 0.0 }
        when {
            lower == "normal" -> Unit // resets whichever component; all default to normal
            lower == "italic" || lower == "oblique" -> {
                style = lower
                // `oblique 10deg`: the angle token belongs to the style.
                if (lower == "oblique" && tokens.getOrNull(index + 1)?.let { parseAngleDeg(it) } != null) {
                    index++
                }
            }
            lower in FONT_VARIANT_CAPS -> variantCaps = lower
            lower in FONT_STRETCH_KEYWORDS && lower != "normal" -> stretch = FONT_STRETCH_KEYWORDS[lower]
            // A percentage before another size token is the stretch;
            // a lone percentage is the size itself.
            lower.endsWith("%") &&
                parseCssNumber(lower.dropLast(1)) != null &&
                tokens.getOrNull(index + 1)?.let {
                    fontSizeDp(it.lowercase().substringBefore('/'), parentFontSizeDp)
                } != null ->
                stretch = parseCssNumber(lower.dropLast(1))?.takeIf { it > 0.0 } ?: return null
            parseFontWeight(lower) != null && lower !in FONT_SIZE_KEYWORDS && parsedSize == null ->
                weight = parseFontWeight(lower)
            parsedSize != null -> {
                sizeDp = parsedSize
                val slash = lower.substringAfter('/', "")
                lineHeight = when {
                    slash.isEmpty() && !lower.contains('/') -> null
                    slash == "normal" -> null
                    else -> parseCssNumber(slash)
                        ?: cssLengthDp(slash, viewport, percentBaseDp = parsedSize)
                            ?.div(parsedSize)
                        ?: return null
                }
                if (lineHeight != null && lineHeight <= 0.0) return null
            }
            else -> return null
        }
        index++
    }
    val size = sizeDp ?: return null
    val familyText = tokens.drop(index).joinToString(" ")
    val families = splitTopLevelCommas(familyText)
        .map { it.trim().trim('"', '\'').replace(WHITESPACE_RUN, " ") }
        .filter { it.isNotEmpty() }
    if (families.isEmpty()) return null
    return FontShorthand(style, variantCaps, weight, stretch, size, lineHeight, families)
}

/** `font-variant` token categories; each token lands in exactly one. */
internal val FONT_VARIANT_KEYWORDS: Map<String, String> = mapOf(
    "normal" to "Normal",
    "none" to "None",
    "small-caps" to "SmallCaps",
    "all-small-caps" to "AllSmallCaps",
    "petite-caps" to "PetiteCaps",
    "all-petite-caps" to "AllPetiteCaps",
    "unicase" to "Unicase",
    "titling-caps" to "TitlingCaps",
    "common-ligatures" to "CommonLigatures",
    "no-common-ligatures" to "NoCommonLigatures",
    "discretionary-ligatures" to "DiscretionaryLigatures",
    "no-discretionary-ligatures" to "NoDiscretionaryLigatures",
    "historical-ligatures" to "HistoricalLigatures",
    "no-historical-ligatures" to "NoHistoricalLigatures",
    "contextual" to "Contextual",
    "no-contextual" to "NoContextual",
    "lining-nums" to "LiningNums",
    "oldstyle-nums" to "OldstyleNums",
    "proportional-nums" to "ProportionalNums",
    "tabular-nums" to "TabularNums",
    "diagonal-fractions" to "DiagonalFractions",
    "stacked-fractions" to "StackedFractions",
    "ordinal" to "Ordinal",
    "slashed-zero" to "SlashedZero",
    "jis78" to "Jis78",
    "jis83" to "Jis83",
    "jis90" to "Jis90",
    "jis04" to "Jis04",
    "simplified" to "Simplified",
    "traditional" to "Traditional",
    "full-width" to "FullWidth",
    "proportional-width" to "ProportionalWidth",
    "ruby" to "Ruby",
    "sub" to "Sub",
    "super" to "Super",
    "emoji" to "Emoji",
    "text" to "Text",
    "unicode" to "Unicode",
)

/** Declared `font-variant` enum entries, or the inherited ones. */
internal fun declaredFontVariant(
    inherited: List<String>?,
    shorthandCaps: String?,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
): List<String>? {
    var variant = shorthandCaps?.let { listOf(FONT_VARIANT_KEYWORDS.getValue(it)) } ?: inherited
    take("font-variant")?.let { value ->
        val tokens = splitValueTokens(value.trim().lowercase())
        val entries = tokens.map { FONT_VARIANT_KEYWORDS[it] }
        val standalone = tokens.size == 1 && tokens[0] in setOf("normal", "none")
        if (tokens.isEmpty() || entries.any { it == null } || (!standalone && "Normal" in entries)) {
            invalid("font-variant", value, "normal, none, or variant keywords like small-caps")
        } else {
            variant = entries.filterNotNull()
        }
    }
    return variant
}

/** Declared `font-stretch` as a percentage, or the inherited one. */
internal fun declaredFontStretch(
    inherited: Double?,
    shorthandPercent: Double?,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
): Double? {
    var stretch = shorthandPercent ?: inherited
    take("font-stretch")?.let { value ->
        val text = value.trim().lowercase()
        val parsed = FONT_STRETCH_KEYWORDS[text]
            ?: if (text.endsWith("%")) {
                parseCssNumber(text.dropLast(1))?.takeIf { it > 0.0 }
            } else {
                null
            }
        if (parsed == null) {
            invalid("font-stretch", value, "a stretch keyword or a positive percentage")
        } else {
            stretch = parsed
        }
    }
    return stretch
}

/**
 * Declared `font-feature-settings` / `font-variation-settings` as a
 * tag-to-number map (`normal` is the empty map); feature values accept
 * `on`/`off`, variation values are plain numbers.
 */
internal fun declaredFontSettings(
    inherited: Map<String, Double>?,
    property: String,
    feature: Boolean,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
): Map<String, Double>? {
    var settings = inherited
    take(property)?.let { value ->
        val parsed = parseFontSettings(value, feature)
        if (parsed == null) {
            invalid(property, value, "normal, or quoted 4-character tags with numeric values")
        } else {
            settings = parsed
        }
    }
    return settings
}

internal fun parseFontSettings(value: String, feature: Boolean): Map<String, Double>? {
    val text = value.trim()
    if (text.lowercase() == "normal") return emptyMap()
    val settings = linkedMapOf<String, Double>()
    for (part in splitTopLevelCommas(text)) {
        val tokens = splitValueTokens(part.trim())
        if (tokens.isEmpty() || tokens.size > 2) return null
        val tag = unquoteCssString(tokens[0]) ?: return null
        if (tag.length != 4) return null
        val raw = tokens.getOrNull(1)?.lowercase()
        val number = when {
            raw == null && feature -> 1.0
            raw == "on" && feature -> 1.0
            raw == "off" && feature -> 0.0
            raw != null -> parseCssNumber(raw)?.takeIf { !feature || it >= 0.0 }
            else -> null
        } ?: return null
        settings[tag] = number
    }
    return if (settings.isEmpty()) null else settings
}

internal val TEXT_RENDERING_KEYWORDS: Map<String, String> = mapOf(
    "auto" to "Auto",
    "optimizespeed" to "OptimizeSpeed",
    "optimizelegibility" to "OptimizeLegibility",
    "geometricprecision" to "GeometricPrecision",
)

internal val WRITING_MODE_KEYWORDS: Map<String, String> = keywordMap(
    "horizontal-tb",
    "vertical-rl",
    "vertical-lr",
    "sideways-rl",
    "sideways-lr",
)

/** Declared inherited keyword as its enum entry name, or the inherited one. */
internal fun declaredEnumEntry(
    inherited: String?,
    property: String,
    keywords: Map<String, String>,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
): String? {
    var entry = inherited
    take(property)?.let { value ->
        val parsed = keywords[value.trim().lowercase()]
        if (parsed == null) {
            invalid(property, value, "one of ${keywords.keys.joinToString(", ")}")
        } else {
            entry = parsed
        }
    }
    return entry
}

/** The resolved inherited font/text values land as typed props. */
internal fun applyFontProps(draft: NodeDraft, style: InheritedStyle) {
    style.fontVariant?.let { entries ->
        draft.props["fontVariant"] =
            PropValue.ListVal(entries.map { PropValue.EnumVal("FontVariant", it) })
        entries.firstOrNull { it in FONT_VARIANT_CAPS_ENTRIES }
            ?.let { draft.props["fontVariantCaps"] = PropValue.EnumVal("FontVariantCaps", it) }
    }
    style.fontStretchPercent?.let {
        draft.props["fontStretch"] = PropValue.Num(it)
        FONT_STRETCH_KEYWORDS.entries.firstOrNull { entry -> entry.value == it }
            ?.let { entry ->
                draft.props["fontStretchKeyword"] =
                    PropValue.EnumVal("FontStretch", pascalCase(entry.key))
            }
    }
    style.fontFeatureSettings?.let { settings ->
        draft.props["fontFeatureSettings"] = if (settings.isEmpty()) {
            PropValue.EnumVal("FontFeatureSettings", "Normal")
        } else {
            PropValue.MapVal(settings.mapValues { PropValue.Num(it.value) })
        }
    }
    style.fontVariationSettings?.let { settings ->
        draft.props["fontVariationSettings"] = if (settings.isEmpty()) {
            PropValue.EnumVal("FontVariationSettings", "Normal")
        } else {
            PropValue.MapVal(settings.mapValues { PropValue.Num(it.value) })
        }
    }
    style.textRendering?.let {
        draft.props["textRendering"] = PropValue.EnumVal("TextRendering", it)
    }
    style.writingMode?.let {
        draft.props["writingMode"] = PropValue.EnumVal("WritingMode", it)
        draft.props["writingModeVertical"] = PropValue.Bool(it != "HorizontalTb")
    }
}

internal val FONT_VARIANT_CAPS_ENTRIES: Set<String> =
    FONT_VARIANT_CAPS.map { FONT_VARIANT_KEYWORDS.getValue(it) }.toSet()

/** One parsed shadow: offsets, blur, spread (box only), color, inset (box only). */
internal data class CssShadow(
    val offsetX: Double,
    val offsetY: Double,
    val blur: Double,
    val spread: Double,
    val color: PropValue.Color?,
    val inset: Boolean,
) {
    fun toPropValue(box: Boolean): PropValue {
        val entries = linkedMapOf<String, PropValue>(
            "offsetX" to PropValue.Dim(offsetX, DimUnit.DP),
            "offsetY" to PropValue.Dim(offsetY, DimUnit.DP),
            "blur" to PropValue.Dim(blur, DimUnit.DP),
        )
        if (box) {
            entries["spread"] = PropValue.Dim(spread, DimUnit.DP)
            entries["inset"] = PropValue.Bool(inset)
        }
        color?.let { entries["color"] = it }
        return PropValue.MapVal(entries)
    }
}

/**
 * `box-shadow` / `text-shadow` as a list of typed shadow maps
 * (`none` as an enum). A non-inset box shadow also feeds
 * `Style.elevation` — the renderer's one simple shadow command — from
 * its blur radius (or its larger offset when unblurred); that paint is
 * an approximation, the typed map stays exact. Text shadows have no
 * renderer command and stay declared.
 */
internal fun HtmlConverter.applyShadows(
    draft: NodeDraft,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    for ((property, box) in listOf("box-shadow" to true, "text-shadow" to false)) {
        take(property)?.let { value ->
            if (value.trim().lowercase() == "none") {
                draft.props[camelCase(property)] = PropValue.EnumVal(pascalCase(property), "None")
                return@let
            }
            val shadows = splitTopLevelCommas(value).map { parseShadow(it.trim(), draft, box) }
            if (shadows.isEmpty() || shadows.any { it == null }) {
                invalid(
                    property,
                    value,
                    if (box) {
                        "none, or shadows of 2-4 lengths with optional inset and color"
                    } else {
                        "none, or shadows of 2-3 lengths with optional color"
                    },
                )
            } else {
                val parsed = shadows.filterNotNull()
                draft.props[camelCase(property)] =
                    PropValue.ListVal(parsed.map { it.toPropValue(box) })
                if (box) {
                    parsed.firstOrNull { !it.inset }?.let { shadow ->
                        val elevation = if (shadow.blur > 0.0) {
                            shadow.blur
                        } else {
                            maxOf(kotlin.math.abs(shadow.offsetX), kotlin.math.abs(shadow.offsetY))
                        }
                        if (elevation > 0.0) draft.elevation = elevation
                    }
                }
            }
        }
    }
}

internal fun HtmlConverter.parseShadow(text: String, draft: NodeDraft, box: Boolean): CssShadow? {
    val lengths = mutableListOf<Double>()
    var color: PropValue.Color? = null
    var inset = false
    for (token in splitValueTokens(text)) {
        val lower = token.lowercase()
        val parsedColor = parseCssColor(token)
        val length = cssLengthDp(token, viewport, fontSizeDp = draft.fontSizeDp)
        when {
            box && lower == "inset" && !inset -> inset = true
            parsedColor != null && color == null -> color = parsedColor
            length != null && !token.endsWith("%") -> lengths += length
            else -> return null
        }
    }
    val maxLengths = if (box) 4 else 3
    if (lengths.size !in 2..maxLengths) return null
    val blur = lengths.getOrElse(2) { 0.0 }
    if (blur < 0.0) return null
    return CssShadow(
        offsetX = lengths[0],
        offsetY = lengths[1],
        blur = blur,
        spread = if (box) lengths.getOrElse(3) { 0.0 } else 0.0,
        color = color,
        inset = inset,
    )
}
