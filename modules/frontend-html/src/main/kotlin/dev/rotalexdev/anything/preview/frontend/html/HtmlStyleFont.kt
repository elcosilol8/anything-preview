package dev.rotalexdev.anything.preview.frontend.html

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
        val normalMixed = !standalone && "Normal" in entries
        if (tokens.isEmpty() || entries.any { it == null } || normalMixed) {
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
