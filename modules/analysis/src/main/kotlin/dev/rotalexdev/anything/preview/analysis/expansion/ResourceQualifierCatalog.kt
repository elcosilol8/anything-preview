package dev.rotalexdev.anything.preview.analysis.expansion

/*
 * Resource qualifier and locale catalogs for i18n/resource rules:
 * language codes used in `values-<locale>` folders and the qualifier
 * families Android recognizes in resource directory names.
 */

/**
 * One language code usable as a resource qualifier.
 */
public data class LocaleInfo(public val code: String, public val language: String) {
    public val isLegacyCode: Boolean get() = code in setOf("in", "iw", "ji", "jw")

    public val modernCode: String
        get() = when (code) {
            "in" -> "id"
            "iw" -> "he"
            "ji" -> "yi"
            "jw" -> "jv"
            else -> code
        }

    public val isRtl: Boolean get() = code in setOf("ar", "fa", "he", "iw", "ur")
}

/**
 * Locale catalog.
 */
internal object LocaleCatalogData {
    public val entries: List<LocaleInfo> = listOf(
        LocaleInfo(
            code = "af",
            language = "Afrikaans",
        ),
        LocaleInfo(
            code = "am",
            language = "Amharic",
        ),
        LocaleInfo(
            code = "ar",
            language = "Arabic",
        ),
        LocaleInfo(
            code = "az",
            language = "Azerbaijani",
        ),
        LocaleInfo(
            code = "be",
            language = "Belarusian",
        ),
        LocaleInfo(
            code = "bg",
            language = "Bulgarian",
        ),
        LocaleInfo(
            code = "bn",
            language = "Bengali",
        ),
        LocaleInfo(
            code = "bs",
            language = "Bosnian",
        ),
        LocaleInfo(
            code = "ca",
            language = "Catalan",
        ),
        LocaleInfo(
            code = "cs",
            language = "Czech",
        ),
        LocaleInfo(
            code = "da",
            language = "Danish",
        ),
        LocaleInfo(
            code = "de",
            language = "German",
        ),
        LocaleInfo(
            code = "el",
            language = "Greek",
        ),
        LocaleInfo(
            code = "en",
            language = "English",
        ),
        LocaleInfo(
            code = "es",
            language = "Spanish",
        ),
        LocaleInfo(
            code = "et",
            language = "Estonian",
        ),
        LocaleInfo(
            code = "eu",
            language = "Basque",
        ),
        LocaleInfo(
            code = "fa",
            language = "Persian",
        ),
        LocaleInfo(
            code = "fi",
            language = "Finnish",
        ),
        LocaleInfo(
            code = "fr",
            language = "French",
        ),
        LocaleInfo(
            code = "gl",
            language = "Galician",
        ),
        LocaleInfo(
            code = "gu",
            language = "Gujarati",
        ),
        LocaleInfo(
            code = "he",
            language = "Hebrew",
        ),
        LocaleInfo(
            code = "hi",
            language = "Hindi",
        ),
        LocaleInfo(
            code = "hr",
            language = "Croatian",
        ),
        LocaleInfo(
            code = "hu",
            language = "Hungarian",
        ),
        LocaleInfo(
            code = "hy",
            language = "Armenian",
        ),
        LocaleInfo(
            code = "id",
            language = "Indonesian",
        ),
        LocaleInfo(
            code = "is",
            language = "Icelandic",
        ),
        LocaleInfo(
            code = "it",
            language = "Italian",
        ),
        LocaleInfo(
            code = "ja",
            language = "Japanese",
        ),
        LocaleInfo(
            code = "ka",
            language = "Georgian",
        ),
        LocaleInfo(
            code = "kk",
            language = "Kazakh",
        ),
        LocaleInfo(
            code = "km",
            language = "Khmer",
        ),
        LocaleInfo(
            code = "kn",
            language = "Kannada",
        ),
        LocaleInfo(
            code = "ko",
            language = "Korean",
        ),
        LocaleInfo(
            code = "ky",
            language = "Kyrgyz",
        ),
        LocaleInfo(
            code = "lo",
            language = "Lao",
        ),
        LocaleInfo(
            code = "lt",
            language = "Lithuanian",
        ),
        LocaleInfo(
            code = "lv",
            language = "Latvian",
        ),
        LocaleInfo(
            code = "mk",
            language = "Macedonian",
        ),
        LocaleInfo(
            code = "ml",
            language = "Malayalam",
        ),
        LocaleInfo(
            code = "mn",
            language = "Mongolian",
        ),
        LocaleInfo(
            code = "mr",
            language = "Marathi",
        ),
        LocaleInfo(
            code = "ms",
            language = "Malay",
        ),
        LocaleInfo(
            code = "my",
            language = "Burmese",
        ),
        LocaleInfo(
            code = "nb",
            language = "Norwegian-Bokmal",
        ),
        LocaleInfo(
            code = "ne",
            language = "Nepali",
        ),
        LocaleInfo(
            code = "nl",
            language = "Dutch",
        ),
        LocaleInfo(
            code = "or",
            language = "Odia",
        ),
        LocaleInfo(
            code = "pa",
            language = "Punjabi",
        ),
        LocaleInfo(
            code = "pl",
            language = "Polish",
        ),
        LocaleInfo(
            code = "pt",
            language = "Portuguese",
        ),
        LocaleInfo(
            code = "ro",
            language = "Romanian",
        ),
        LocaleInfo(
            code = "ru",
            language = "Russian",
        ),
        LocaleInfo(
            code = "si",
            language = "Sinhala",
        ),
        LocaleInfo(
            code = "sk",
            language = "Slovak",
        ),
        LocaleInfo(
            code = "sl",
            language = "Slovenian",
        ),
        LocaleInfo(
            code = "sq",
            language = "Albanian",
        ),
        LocaleInfo(
            code = "sr",
            language = "Serbian",
        ),
        LocaleInfo(
            code = "sv",
            language = "Swedish",
        ),
        LocaleInfo(
            code = "sw",
            language = "Swahili",
        ),
        LocaleInfo(
            code = "ta",
            language = "Tamil",
        ),
        LocaleInfo(
            code = "te",
            language = "Telugu",
        ),
        LocaleInfo(
            code = "th",
            language = "Thai",
        ),
        LocaleInfo(
            code = "tl",
            language = "Tagalog",
        ),
        LocaleInfo(
            code = "tr",
            language = "Turkish",
        ),
        LocaleInfo(
            code = "uk",
            language = "Ukrainian",
        ),
        LocaleInfo(
            code = "ur",
            language = "Urdu",
        ),
        LocaleInfo(
            code = "uz",
            language = "Uzbek",
        ),
        LocaleInfo(
            code = "vi",
            language = "Vietnamese",
        ),
        LocaleInfo(
            code = "zh",
            language = "Chinese",
        ),
        LocaleInfo(
            code = "zu",
            language = "Zulu",
        ),
        LocaleInfo(
            code = "fil",
            language = "Filipino",
        ),
        LocaleInfo(
            code = "in",
            language = "Indonesian-legacy",
        ),
        LocaleInfo(
            code = "iw",
            language = "Hebrew-legacy",
        ),
        LocaleInfo(
            code = "ji",
            language = "Yiddish-legacy",
        ),
        LocaleInfo(
            code = "jw",
            language = "Javanese-legacy",
        ),
    )
}

/**
 * One resource qualifier prefix and its family.
 */
public data class QualifierInfo(public val prefix: String, public val family: String)

/**
 * Qualifier catalog.
 */
internal object QualifierCatalogData {
    public val entries: List<QualifierInfo> = listOf(
        QualifierInfo(
            prefix = "mcc",
            family = "mobile-country-code",
        ),
        QualifierInfo(
            prefix = "mnc",
            family = "mobile-network-code",
        ),
        QualifierInfo(
            prefix = "ldrtl",
            family = "layout-direction-rtl",
        ),
        QualifierInfo(
            prefix = "ldltr",
            family = "layout-direction-ltr",
        ),
        QualifierInfo(
            prefix = "sw",
            family = "smallest-width",
        ),
        QualifierInfo(
            prefix = "w",
            family = "available-width",
        ),
        QualifierInfo(
            prefix = "h",
            family = "available-height",
        ),
        QualifierInfo(
            prefix = "small",
            family = "screen-size",
        ),
        QualifierInfo(
            prefix = "normal",
            family = "screen-size",
        ),
        QualifierInfo(
            prefix = "large",
            family = "screen-size",
        ),
        QualifierInfo(
            prefix = "xlarge",
            family = "screen-size",
        ),
        QualifierInfo(
            prefix = "long",
            family = "screen-aspect",
        ),
        QualifierInfo(
            prefix = "notlong",
            family = "screen-aspect",
        ),
        QualifierInfo(
            prefix = "round",
            family = "screen-shape",
        ),
        QualifierInfo(
            prefix = "notround",
            family = "screen-shape",
        ),
        QualifierInfo(
            prefix = "widecg",
            family = "color-gamut",
        ),
        QualifierInfo(
            prefix = "nowidecg",
            family = "color-gamut",
        ),
        QualifierInfo(
            prefix = "highdr",
            family = "dynamic-range",
        ),
        QualifierInfo(
            prefix = "lowdr",
            family = "dynamic-range",
        ),
        QualifierInfo(
            prefix = "port",
            family = "orientation",
        ),
        QualifierInfo(
            prefix = "land",
            family = "orientation",
        ),
        QualifierInfo(
            prefix = "car",
            family = "ui-mode",
        ),
        QualifierInfo(
            prefix = "desk",
            family = "ui-mode",
        ),
        QualifierInfo(
            prefix = "television",
            family = "ui-mode",
        ),
        QualifierInfo(
            prefix = "appliance",
            family = "ui-mode",
        ),
        QualifierInfo(
            prefix = "watch",
            family = "ui-mode",
        ),
        QualifierInfo(
            prefix = "vrheadset",
            family = "ui-mode",
        ),
        QualifierInfo(
            prefix = "night",
            family = "night-mode",
        ),
        QualifierInfo(
            prefix = "notnight",
            family = "night-mode",
        ),
        QualifierInfo(
            prefix = "ldpi",
            family = "density",
        ),
        QualifierInfo(
            prefix = "mdpi",
            family = "density",
        ),
        QualifierInfo(
            prefix = "hdpi",
            family = "density",
        ),
        QualifierInfo(
            prefix = "xhdpi",
            family = "density",
        ),
        QualifierInfo(
            prefix = "xxhdpi",
            family = "density",
        ),
        QualifierInfo(
            prefix = "xxxhdpi",
            family = "density",
        ),
        QualifierInfo(
            prefix = "nodpi",
            family = "density",
        ),
        QualifierInfo(
            prefix = "tvdpi",
            family = "density",
        ),
        QualifierInfo(
            prefix = "anydpi",
            family = "density",
        ),
        QualifierInfo(
            prefix = "notouch",
            family = "touchscreen",
        ),
        QualifierInfo(
            prefix = "finger",
            family = "touchscreen",
        ),
        QualifierInfo(
            prefix = "keysexposed",
            family = "keyboard-availability",
        ),
        QualifierInfo(
            prefix = "keyshidden",
            family = "keyboard-availability",
        ),
        QualifierInfo(
            prefix = "keyssoft",
            family = "keyboard-availability",
        ),
        QualifierInfo(
            prefix = "nokeys",
            family = "primary-text-input",
        ),
        QualifierInfo(
            prefix = "qwerty",
            family = "primary-text-input",
        ),
        QualifierInfo(
            prefix = "12key",
            family = "primary-text-input",
        ),
        QualifierInfo(
            prefix = "navexposed",
            family = "navigation-availability",
        ),
        QualifierInfo(
            prefix = "navhidden",
            family = "navigation-availability",
        ),
        QualifierInfo(
            prefix = "nonav",
            family = "navigation-method",
        ),
        QualifierInfo(
            prefix = "dpad",
            family = "navigation-method",
        ),
        QualifierInfo(
            prefix = "trackball",
            family = "navigation-method",
        ),
        QualifierInfo(
            prefix = "wheel",
            family = "navigation-method",
        ),
        QualifierInfo(
            prefix = "v",
            family = "API-level",
        ),
    )
}

/** Lookup and parsing for resource directory qualifiers. */
public object ResourceQualifiers {
    public val locales: List<LocaleInfo> = LocaleCatalogData.entries

    public val qualifiers: List<QualifierInfo> = QualifierCatalogData.entries

    private val localeByCode: Map<String, LocaleInfo> =
        locales.associateBy { it.code }

    public fun locale(code: String): LocaleInfo? = localeByCode[code]

    public fun isLocaleCode(code: String): Boolean = code in localeByCode

    public fun rtlLocales(): List<LocaleInfo> = locales.filter { it.isRtl }

    /**
     * Splits a resource directory name like `values-es-rAR-night` or
     * `layout-sw600dp-land` into (base, qualifier segments).
     */
    public fun parseDirectory(name: String): Pair<String, List<String>> {
        val parts = name.split('-')
        return parts.first() to parts.drop(1)
    }

    /** Locale segment of a directory name, when present. */
    public fun localeOfDirectory(name: String): LocaleInfo? {
        val (_, segments) = parseDirectory(name)
        val first = segments.firstOrNull() ?: return null
        return locale(first.removePrefix("b+").substringBefore('+'))
    }

    /** Qualifier families present in a directory name. */
    public fun familiesOfDirectory(name: String): List<String> {
        val (_, segments) = parseDirectory(name)
        return segments.mapNotNull { segment ->
            qualifiers.firstOrNull { qualifier ->
                segment == qualifier.prefix ||
                    (
                        segment.startsWith(qualifier.prefix) &&
                            segment.drop(qualifier.prefix.length).all { it.isDigit() }
                        )
            }?.family
        }
    }

    /** True when qualifier order violates Android's required precedence. */
    public fun hasInvalidOrder(name: String): Boolean {
        val families = familiesOfDirectory(name)
        val order = listOf(
            "mobile-country-code", "mobile-network-code", "layout-direction-rtl",
            "layout-direction-ltr", "smallest-width", "available-width",
            "available-height", "screen-size", "screen-aspect", "screen-shape",
            "color-gamut", "dynamic-range", "orientation", "ui-mode",
            "night-mode", "density", "touchscreen", "keyboard-availability",
            "primary-text-input", "navigation-availability", "navigation-method",
            "API-level",
        )
        val indices = families.map { order.indexOf(it) }.filter { it >= 0 }
        return indices != indices.sorted()
    }

    /** Density qualifier to scale factor, mdpi = 1. */
    public fun densityScale(qualifier: String): Double? = when (qualifier) {
        "ldpi" -> 0.75
        "mdpi" -> 1.0
        "tvdpi" -> 1.33
        "hdpi" -> 1.5
        "xhdpi" -> 2.0
        "xxhdpi" -> 3.0
        "xxxhdpi" -> 4.0
        else -> null
    }
}
