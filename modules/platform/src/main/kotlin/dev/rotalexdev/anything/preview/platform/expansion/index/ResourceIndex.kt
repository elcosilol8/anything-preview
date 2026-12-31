package dev.rotalexdev.anything.preview.platform.expansion.index

/*
 * Resource index: typed resources, qualifiers, best-match resolution.
 */

/** Android-style resource type: folder, value kind, and file rules. */
public enum class ResourceType(
    public val folder: String,
    public val label: String,
    public val valueKind: String,
    public val fileBased: Boolean,
) {
    STRING("values", "String", "text", false),
    COLOR("values", "Color", "color", false),
    DIMEN("values", "Dimension", "dimension", false),
    BOOL("values", "Boolean", "boolean", false),
    INTEGER("values", "Integer", "integer", false),
    FRACTION("values", "Fraction", "fraction", false),
    PLURALS("values", "Plurals", "plurals", false),
    ARRAY("values", "Array", "array", false),
    STYLE("values", "Style", "style", false),
    ATTR("values", "Attribute", "attr", false),
    ID("values", "Id", "id", false),
    DRAWABLE("drawable", "Drawable", "drawable", true),
    MIPMAP("mipmap", "Mipmap", "image", true),
    LAYOUT("layout", "Layout", "layout", true),
    MENU("menu", "Menu", "menu", true),
    NAVIGATION("navigation", "Navigation", "navigation", true),
    ANIM("anim", "Animation", "animation", true),
    ANIMATOR("animator", "Animator", "animator", true),
    TRANSITION("transition", "Transition", "transition", true),
    FONT("font", "Font", "font", true),
    RAW("raw", "Raw", "raw", true),
    XML("xml", "XML", "xml", true),
    COLOR_STATE_LIST("color", "Color state list", "color-state-list", true),
    INTERPOLATOR("interpolator", "Interpolator", "interpolator", true),
    ;

    /** Stable wire name, also the `R.<type>` segment. */
    public val wireName: String get() = name.lowercase()

    /** Reference syntax such as `@string/app_name`. */
    public fun reference(name: String): String = "@$wireName/$name"

    /** Code reference such as `R.string.app_name`. */
    public fun codeReference(name: String): String = "R.$wireName.$name"

    /** Companion lookups. */
    public companion object {
        /** Type by wire name, or null. */
        public fun byWireName(wireName: String): ResourceType? =
            entries.firstOrNull { type -> type.wireName == wireName }

        /** Types stored in a folder such as `values` or `layout`. */
        public fun inFolder(folder: String): List<ResourceType> = entries.filter { type -> type.folder == folder }
    }
}

/** Density bucket with its dpi and scale relative to mdpi. */
public enum class DensityBucket(public val dpi: Int, public val scale: Double, public val qualifier: String) {
    LDPI(120, 0.75, "ldpi"),
    MDPI(160, 1.0, "mdpi"),
    HDPI(240, 1.5, "hdpi"),
    XHDPI(320, 2.0, "xhdpi"),
    XXHDPI(480, 3.0, "xxhdpi"),
    XXXHDPI(640, 4.0, "xxxhdpi"),
    NODPI(0, 1.0, "nodpi"),
    TVDPI(213, 1.33125, "tvdpi"),
    ANYDPI(0, 1.0, "anydpi"),
    ;

    /** Convert dp to px at this density. */
    public fun dpToPx(dp: Double): Double = dp * scale

    /** Convert px to dp at this density. */
    public fun pxToDp(px: Double): Double = if (scale == 0.0) px else px / scale

    /** Companion lookups. */
    public companion object {
        /** Bucket by qualifier word, or null. */
        public fun byQualifier(qualifier: String): DensityBucket? =
            entries.firstOrNull { bucket -> bucket.qualifier == qualifier }

        /** Closest bucket for a device dpi (nodpi/anydpi excluded). */
        public fun closestTo(dpi: Int): DensityBucket = entries.filter { bucket -> bucket.dpi > 0 }
            .minByOrNull { bucket -> kotlin.math.abs(bucket.dpi - dpi) } ?: MDPI
    }
}

/** Night mode qualifier. */
public enum class NightMode(public val qualifier: String) {
    NIGHT("night"),
    NOT_NIGHT("notnight"),
    ;

    /** Companion parsing. */
    public companion object {
        /** Parse a qualifier word, or null. */
        public fun parse(word: String): NightMode? = entries.firstOrNull { mode -> mode.qualifier == word }
    }
}

/** Orientation qualifier. */
public enum class OrientationQualifier(public val qualifier: String) {
    PORTRAIT("port"),
    LANDSCAPE("land"),
    SQUARE("square"),
    ;

    /** Companion parsing. */
    public companion object {
        /** Parse a qualifier word, or null. */
        public fun parse(word: String): OrientationQualifier? =
            entries.firstOrNull { orientation -> orientation.qualifier == word }
    }
}

/** Screen size bucket qualifier. */
public enum class ScreenSizeBucket(public val qualifier: String, public val minWidthDp: Int) {
    SMALL("small", 320),
    NORMAL("normal", 470),
    LARGE("large", 640),
    XLARGE("xlarge", 960),
    ;

    /** Companion helpers. */
    public companion object {
        /** Parse a qualifier word, or null. */
        public fun parse(word: String): ScreenSizeBucket? = entries.firstOrNull { bucket -> bucket.qualifier == word }

        /** Largest bucket whose minimum fits [widthDp]. */
        public fun forWidth(widthDp: Int): ScreenSizeBucket = entries.filter { bucket -> widthDp >= bucket.minWidthDp }
            .maxByOrNull { bucket -> bucket.minWidthDp } ?: SMALL
    }
}

/** Layout direction qualifier. */
public enum class LayoutDirectionQualifier(public val qualifier: String) {
    LTR("ldltr"),
    RTL("ldrtl"),
    ;

    /** Companion parsing. */
    public companion object {
        /** Parse a qualifier word, or null. */
        public fun parse(word: String): LayoutDirectionQualifier? =
            entries.firstOrNull { direction -> direction.qualifier == word }
    }
}

/** UI mode qualifier. */
public enum class UiModeQualifier(public val qualifier: String) {
    CAR("car"),
    DESK("desk"),
    TELEVISION("television"),
    APPLIANCE("appliance"),
    WATCH("watch"),
    VR_HEADSET("vrheadset"),
    ;

    /** Companion parsing. */
    public companion object {
        /** Parse a qualifier word, or null. */
        public fun parse(word: String): UiModeQualifier? = entries.firstOrNull { mode -> mode.qualifier == word }
    }
}

/**
 * Parsed resource qualifiers of one variant folder such as
 * `values-es-night-xhdpi` or `layout-land-sw600dp-v31`.
 */
public data class ResourceQualifiers(
    public val locale: String? = null,
    public val density: DensityBucket? = null,
    public val nightMode: NightMode? = null,
    public val orientation: OrientationQualifier? = null,
    public val screenSize: ScreenSizeBucket? = null,
    public val smallestWidthDp: Int? = null,
    public val availableWidthDp: Int? = null,
    public val availableHeightDp: Int? = null,
    public val sdkVersion: Int? = null,
    public val layoutDirection: LayoutDirectionQualifier? = null,
    public val uiMode: UiModeQualifier? = null,
    public val longScreen: Boolean? = null,
    public val roundScreen: Boolean? = null,
    public val wideColorGamut: Boolean? = null,
    public val highDynamicRange: Boolean? = null,
    public val unknown: List<String> = emptyList(),
) {
    /** Number of specified qualifiers; more specific variants score higher. */
    public val specificity: Int
        get() = listOf(
            locale, density, nightMode, orientation, screenSize, smallestWidthDp,
            availableWidthDp, availableHeightDp, sdkVersion, layoutDirection, uiMode,
            longScreen, roundScreen, wideColorGamut, highDynamicRange,
        ).count { qualifier -> qualifier != null }

    /** Folder suffix rendering, in Android precedence order. */
    public fun renderSuffix(): String {
        val parts = sizeParts() + displayParts() + unknown
        return if (parts.isEmpty()) "" else "-" + parts.joinToString("-")
    }

    private fun sizeParts(): List<String> {
        val parts = mutableListOf<String>()
        locale?.let { value -> parts += value }
        layoutDirection?.let { value -> parts += value.qualifier }
        smallestWidthDp?.let { value -> parts += "sw${value}dp" }
        availableWidthDp?.let { value -> parts += "w${value}dp" }
        availableHeightDp?.let { value -> parts += "h${value}dp" }
        screenSize?.let { value -> parts += value.qualifier }
        longScreen?.let { value -> parts += if (value) "long" else "notlong" }
        roundScreen?.let { value -> parts += if (value) "round" else "notround" }
        return parts
    }

    private fun displayParts(): List<String> {
        val parts = mutableListOf<String>()
        wideColorGamut?.let { value -> parts += if (value) "widecg" else "nowidecg" }
        highDynamicRange?.let { value -> parts += if (value) "highdr" else "lowdr" }
        orientation?.let { value -> parts += value.qualifier }
        uiMode?.let { value -> parts += value.qualifier }
        nightMode?.let { value -> parts += value.qualifier }
        density?.let { value -> parts += value.qualifier }
        sdkVersion?.let { value -> parts += "v$value" }
        return parts
    }

    /** Companion parser. */
    public companion object {
        /** The unqualified (default) variant. */
        public val DEFAULT: ResourceQualifiers = ResourceQualifiers()

        /**
         * Parse qualifier words after the folder name. Locale is a
         * 2-3 letter language, optionally `-rXX` region; the parser is
         * deliberately permissive and keeps unknown words.
         */
        public fun parse(words: List<String>): ResourceQualifiers {
            var result = ResourceQualifiers()
            val unknown = mutableListOf<String>()
            var index = 0
            while (index < words.size) {
                val word = words[index].lowercase()
                val enumResult = parseEnumWord(result, word)
                val booleanResult = if (enumResult == null) parseBooleanWord(result, word) else null
                val numericResult = if (enumResult == null && booleanResult == null) {
                    parseNumericWord(result, word)
                } else {
                    null
                }
                val localeResult = if (enumResult == null && booleanResult == null && numericResult == null) {
                    parseLocaleWord(result, words, index)
                } else {
                    null
                }
                when {
                    enumResult != null -> result = enumResult
                    booleanResult != null -> result = booleanResult
                    numericResult != null -> result = numericResult
                    localeResult != null -> {
                        result = localeResult.first
                        index += localeResult.second
                    }
                    else -> unknown += word
                }
                index++
            }
            return result.copy(unknown = unknown)
        }

        private fun parseEnumWord(result: ResourceQualifiers, word: String): ResourceQualifiers? {
            val density = DensityBucket.byQualifier(word)
            val night = NightMode.parse(word)
            val orientation = OrientationQualifier.parse(word)
            val screenSize = ScreenSizeBucket.parse(word)
            val direction = LayoutDirectionQualifier.parse(word)
            val uiMode = UiModeQualifier.parse(word)
            return when {
                density != null -> result.copy(density = density)
                night != null -> result.copy(nightMode = night)
                orientation != null -> result.copy(orientation = orientation)
                screenSize != null -> result.copy(screenSize = screenSize)
                direction != null -> result.copy(layoutDirection = direction)
                uiMode != null -> result.copy(uiMode = uiMode)
                else -> null
            }
        }

        private fun parseBooleanWord(result: ResourceQualifiers, word: String): ResourceQualifiers? = when (word) {
            "long" -> result.copy(longScreen = true)
            "notlong" -> result.copy(longScreen = false)
            "round" -> result.copy(roundScreen = true)
            "notround" -> result.copy(roundScreen = false)
            "widecg" -> result.copy(wideColorGamut = true)
            "nowidecg" -> result.copy(wideColorGamut = false)
            "highdr" -> result.copy(highDynamicRange = true)
            "lowdr" -> result.copy(highDynamicRange = false)
            else -> null
        }

        private fun parseNumericWord(result: ResourceQualifiers, word: String): ResourceQualifiers? = when {
            word.startsWith("sw") && word.endsWith("dp") ->
                result.copy(smallestWidthDp = word.drop(2).dropLast(2).toIntOrNull())
            word.startsWith("w") && word.endsWith("dp") ->
                result.copy(availableWidthDp = word.drop(1).dropLast(2).toIntOrNull())
            word.startsWith("h") && word.endsWith("dp") ->
                result.copy(availableHeightDp = word.drop(1).dropLast(2).toIntOrNull())
            isSdkWord(word) -> result.copy(sdkVersion = word.drop(1).toIntOrNull())
            else -> null
        }

        private fun isSdkWord(word: String): Boolean =
            word.length > 1 && word.startsWith("v") && word.drop(1).all { ch -> ch.isDigit() }

        private fun parseLocaleWord(
            result: ResourceQualifiers,
            words: List<String>,
            index: Int,
        ): Pair<ResourceQualifiers, Int>? {
            val word = words[index].lowercase()
            val isLanguage = word.length in 2..3 && word.all { ch -> ch.isLetter() }
            if (!isLanguage || result.locale != null) return null
            val region = words.getOrNull(index + 1)?.lowercase()
            val hasRegion = region != null && region.length == 3 && region.startsWith("r")
            return if (hasRegion) {
                result.copy(locale = "$word-$region") to 1
            } else {
                result.copy(locale = word) to 0
            }
        }

        /** Parse a full folder name such as `values-es-night`. */
        public fun parseFolder(folder: String): Pair<String, ResourceQualifiers> {
            val parts = folder.split('-')
            val base = parts.firstOrNull() ?: folder
            return base to parse(parts.drop(1))
        }
    }
}

/** Device configuration a resource variant is resolved against. */
public data class DeviceConfig(
    public val locale: String = "en",
    public val densityDpi: Int = 420,
    public val nightMode: Boolean = false,
    public val orientation: OrientationQualifier = OrientationQualifier.PORTRAIT,
    public val smallestWidthDp: Int = 360,
    public val availableWidthDp: Int = 360,
    public val availableHeightDp: Int = 640,
    public val sdkVersion: Int = 34,
    public val rtl: Boolean = false,
    public val uiMode: UiModeQualifier? = null,
    public val longScreen: Boolean = true,
    public val roundScreen: Boolean = false,
    public val wideColorGamut: Boolean = false,
    public val highDynamicRange: Boolean = false,
) {
    init {
        require(densityDpi > 0) { "densityDpi must be > 0" }
        require(sdkVersion > 0) { "sdkVersion must be > 0" }
    }

    /** Screen size bucket implied by the smallest width. */
    public val screenSize: ScreenSizeBucket get() = ScreenSizeBucket.forWidth(smallestWidthDp)

    /** Language part of the locale, before any region. */
    public val language: String get() = locale.substringBefore('-').substringBefore('_').lowercase()
}

/** One resource definition: type, name, value, and variant qualifiers. */
public data class ResourceRecord(
    public val type: ResourceType,
    public val name: String,
    public val value: String,
    public val documentId: IndexDocumentId,
    public val qualifiers: ResourceQualifiers = ResourceQualifiers.DEFAULT,
    public val span: SourceSpan? = null,
    public val translatable: Boolean = true,
    public val version: Long = 0,
) {
    init {
        require(name.isNotBlank()) { "ResourceRecord.name must not be blank" }
        require(name.all { ch -> ch.isLowerCase() || ch.isDigit() || ch == '_' || ch == '.' }) {
            "resource name must be lower_snake_case: '$name'"
        }
        require(version >= 0) { "version must be >= 0" }
    }

    /** Lookup key such as `string/app_name`. */
    public val key: String get() = "${type.wireName}/$name"

    /** Folder this variant lives in, for example `values-es-night`. */
    public val folder: String get() = type.folder + qualifiers.renderSuffix()

    /** Convert to a generic index entry. */
    public fun toEntry(): IndexEntryRecord = IndexEntryRecord(
        id = IndexEntryId.of(IndexDomain.RESOURCE, documentId, key + qualifiers.renderSuffix(), span?.start ?: 0),
        domain = IndexDomain.RESOURCE,
        key = key,
        name = name,
        documentId = documentId,
        span = span,
        kind = type.wireName + "-resource",
        tags = buildSet {
            add(type.wireName)
            qualifiers.locale?.let { locale -> add("locale:$locale") }
            if (qualifiers.nightMode == NightMode.NIGHT) add("night")
            if (!translatable) add("not-translatable")
        },
        attributes = buildMap {
            put("value", value)
            put("folder", folder)
            put("qualifiers", qualifiers.renderSuffix().removePrefix("-"))
        },
        version = version,
    )
}

/** Why a variant was eliminated during resolution. */
public enum class EliminationReason(public val label: String) {
    LOCALE_MISMATCH("Locale does not match"),
    NIGHT_MISMATCH("Night mode contradicts device"),
    ORIENTATION_MISMATCH("Orientation contradicts device"),
    SDK_TOO_NEW("Requires a newer SDK"),
    SMALLEST_WIDTH_TOO_LARGE("Smallest width exceeds device"),
    WIDTH_TOO_LARGE("Available width exceeds device"),
    HEIGHT_TOO_LARGE("Available height exceeds device"),
    SCREEN_SIZE_TOO_LARGE("Screen size exceeds device"),
    DIRECTION_MISMATCH("Layout direction contradicts device"),
    UI_MODE_MISMATCH("UI mode contradicts device"),
    LONG_SCREEN_MISMATCH("Long-screen qualifier contradicts device"),
    ROUND_SCREEN_MISMATCH("Round-screen qualifier contradicts device"),
    WIDE_COLOR_MISMATCH("Wide color gamut contradicts device"),
    HDR_MISMATCH("HDR qualifier contradicts device"),
    OUTRANKED("A more specific variant won"),
}

/** Outcome of resolving one resource against a device configuration. */
public data class ResourceResolution(
    public val winner: ResourceRecord?,
    public val eliminated: Map<ResourceRecord, EliminationReason>,
    public val candidates: List<ResourceRecord>,
) {
    /** True when a variant matched. */
    public val found: Boolean get() = winner != null

    /** Human-readable explanation of the resolution. */
    public fun explain(): String = buildString {
        val chosen = winner
        if (chosen == null) {
            appendLine("no variant matched (${candidates.size} candidates)")
        } else {
            appendLine("winner: ${chosen.folder}/${chosen.name} = ${chosen.value}")
        }
        for ((record, reason) in eliminated.entries.sortedBy { entry -> entry.key.folder }) {
            appendLine("  eliminated ${record.folder}/${record.name}: ${reason.label}")
        }
    }.trimEnd()
}

/**
 * Resource index with Android-style best-match resolution:
 * contradicting variants are eliminated first (density never
 * eliminates), then precedence order locale, smallest width,
 * available width/height, screen size, long/round/widecg/hdr,
 * orientation, ui mode, night, density closeness, SDK.
 */
public class ResourceIndex {
    private val records = mutableListOf<ResourceRecord>()

    /** Total resource variants. */
    public val size: Int get() = records.size

    /** Add one variant. */
    public fun add(record: ResourceRecord) {
        records += record
    }

    /** Add many variants. */
    public fun addAll(newRecords: List<ResourceRecord>) {
        records += newRecords
    }

    /** Replace all variants from [documentId]. */
    public fun replaceDocument(documentId: IndexDocumentId, newRecords: List<ResourceRecord>) {
        records.removeAll { record -> record.documentId == documentId }
        records += newRecords
    }

    /** Remove all variants from [documentId]. */
    public fun removeDocument(documentId: IndexDocumentId) {
        records.removeAll { record -> record.documentId == documentId }
    }

    /** Clear the index. */
    public fun clear() {
        records.clear()
    }

    /** All variants of one resource, default variant first. */
    public fun variants(type: ResourceType, name: String): List<ResourceRecord> =
        records.filter { record -> record.type == type && record.name == name }
            .sortedWith(compareBy({ record -> record.qualifiers.specificity }, { record -> record.folder }))

    /** Distinct resource names of one type. */
    public fun names(type: ResourceType): List<String> =
        records.filter { record -> record.type == type }.map { record -> record.name }.distinct().sorted()

    /** Distinct locales present for one resource. */
    public fun locales(type: ResourceType, name: String): List<String> =
        variants(type, name).mapNotNull { record -> record.qualifiers.locale }.distinct().sorted()

    /** Resources missing a translation for [locale] but present by default. */
    public fun missingTranslations(locale: String): List<ResourceRecord> {
        val byKey = records.groupBy { record -> record.key }
        return byKey.values.mapNotNull { variants ->
            val default = variants.firstOrNull { record -> record.qualifiers.locale == null && record.translatable }
            val translated = variants.any { record -> record.qualifiers.locale == locale }
            if (default != null && !translated) default else null
        }.sortedBy { record -> record.key }
    }

    /** Resolve the best variant for [config]. */
    public fun resolve(type: ResourceType, name: String, config: DeviceConfig): ResourceResolution {
        val candidates = variants(type, name)
        val eliminated = mutableMapOf<ResourceRecord, EliminationReason>()
        val survivors = mutableListOf<ResourceRecord>()
        for (candidate in candidates) {
            val reason = contradiction(candidate.qualifiers, config)
            if (reason == null) survivors += candidate else eliminated[candidate] = reason
        }
        val winner = survivors.maxWithOrNull(precedenceComparator(config))
        for (survivor in survivors) {
            if (survivor !== winner) eliminated[survivor] = EliminationReason.OUTRANKED
        }
        return ResourceResolution(winner, eliminated, candidates)
    }

    /** Every record, sorted by key then folder. */
    public fun all(): List<ResourceRecord> =
        records.sortedWith(compareBy({ record -> record.key }, { record -> record.folder }))

    /** Convert every record to a generic entry. */
    public fun toEntries(): List<IndexEntryRecord> = all().map { record -> record.toEntry() }

    /** Counts per resource type. */
    public fun countsByType(): Map<ResourceType, Int> = records.groupingBy { record -> record.type }.eachCount()

    private fun contradiction(qualifiers: ResourceQualifiers, config: DeviceConfig): EliminationReason? =
        localeContradiction(qualifiers, config)
            ?: sizeContradiction(qualifiers, config)
            ?: displayContradiction(qualifiers, config)

    private fun localeContradiction(qualifiers: ResourceQualifiers, config: DeviceConfig): EliminationReason? {
        val localeMismatch = qualifiers.locale != null &&
            qualifiers.locale.substringBefore('-') != config.language
        val nightMismatch = (qualifiers.nightMode == NightMode.NIGHT && !config.nightMode) ||
            (qualifiers.nightMode == NightMode.NOT_NIGHT && config.nightMode)
        val directionMismatch = (qualifiers.layoutDirection == LayoutDirectionQualifier.RTL && !config.rtl) ||
            (qualifiers.layoutDirection == LayoutDirectionQualifier.LTR && config.rtl)
        return when {
            localeMismatch -> EliminationReason.LOCALE_MISMATCH
            nightMismatch -> EliminationReason.NIGHT_MISMATCH
            directionMismatch -> EliminationReason.DIRECTION_MISMATCH
            qualifiers.uiMode != null && qualifiers.uiMode != config.uiMode ->
                EliminationReason.UI_MODE_MISMATCH
            else -> null
        }
    }

    private fun sizeContradiction(qualifiers: ResourceQualifiers, config: DeviceConfig): EliminationReason? {
        val sdkTooNew = (qualifiers.sdkVersion ?: 0) > config.sdkVersion
        val smallestTooLarge = (qualifiers.smallestWidthDp ?: 0) > config.smallestWidthDp
        val widthTooLarge = (qualifiers.availableWidthDp ?: 0) > config.availableWidthDp
        val heightTooLarge = (qualifiers.availableHeightDp ?: 0) > config.availableHeightDp
        val screenTooLarge = (qualifiers.screenSize?.minWidthDp ?: 0) > config.smallestWidthDp
        return when {
            sdkTooNew -> EliminationReason.SDK_TOO_NEW
            smallestTooLarge -> EliminationReason.SMALLEST_WIDTH_TOO_LARGE
            widthTooLarge -> EliminationReason.WIDTH_TOO_LARGE
            heightTooLarge -> EliminationReason.HEIGHT_TOO_LARGE
            screenTooLarge -> EliminationReason.SCREEN_SIZE_TOO_LARGE
            else -> null
        }
    }

    private fun displayContradiction(qualifiers: ResourceQualifiers, config: DeviceConfig): EliminationReason? {
        val orientationMismatch = qualifiers.orientation != null &&
            qualifiers.orientation != config.orientation
        val longMismatch = qualifiers.longScreen != null && qualifiers.longScreen != config.longScreen
        val roundMismatch = qualifiers.roundScreen != null && qualifiers.roundScreen != config.roundScreen
        val wideMismatch = qualifiers.wideColorGamut == true && !config.wideColorGamut
        val hdrMismatch = qualifiers.highDynamicRange == true && !config.highDynamicRange
        return when {
            orientationMismatch -> EliminationReason.ORIENTATION_MISMATCH
            longMismatch -> EliminationReason.LONG_SCREEN_MISMATCH
            roundMismatch -> EliminationReason.ROUND_SCREEN_MISMATCH
            wideMismatch -> EliminationReason.WIDE_COLOR_MISMATCH
            hdrMismatch -> EliminationReason.HDR_MISMATCH
            else -> null
        }
    }

    private fun precedenceComparator(config: DeviceConfig): Comparator<ResourceRecord> =
        compareBy<ResourceRecord> { record -> if (record.qualifiers.locale != null) 1 else 0 }
            .thenBy { record -> record.qualifiers.smallestWidthDp ?: 0 }
            .thenBy { record -> record.qualifiers.availableWidthDp ?: 0 }
            .thenBy { record -> record.qualifiers.availableHeightDp ?: 0 }
            .thenBy { record -> record.qualifiers.screenSize?.minWidthDp ?: 0 }
            .thenBy { record -> if (record.qualifiers.longScreen != null) 1 else 0 }
            .thenBy { record -> if (record.qualifiers.roundScreen != null) 1 else 0 }
            .thenBy { record -> if (record.qualifiers.wideColorGamut != null) 1 else 0 }
            .thenBy { record -> if (record.qualifiers.highDynamicRange != null) 1 else 0 }
            .thenBy { record -> if (record.qualifiers.orientation != null) 1 else 0 }
            .thenBy { record -> if (record.qualifiers.uiMode != null) 1 else 0 }
            .thenBy { record -> if (record.qualifiers.nightMode != null) 1 else 0 }
            .thenBy { record -> densityScore(record.qualifiers.density, config.densityDpi) }
            .thenBy { record -> record.qualifiers.sdkVersion ?: 0 }
            .thenBy { record -> record.qualifiers.specificity }

    private fun densityScore(density: DensityBucket?, deviceDpi: Int): Int = when {
        density == null -> 0
        density == DensityBucket.NODPI || density == DensityBucket.ANYDPI -> 1
        else -> 100000 - kotlin.math.abs(density.dpi - deviceDpi)
    }
}

/** Locales recognised in resource qualifiers (chunk A, 34 entries). */
public object LocaleChunkA {
    /** Entries in chunk A. */
    public val entries: List<LocaleDescriptor> = listOf(
        LocaleDescriptor(
            code = "en",
            englishName = "English",
            nativeName = "English",
            rightToLeft = false,
            qualifierFolder = "values-en",
        ),
        LocaleDescriptor(
            code = "es",
            englishName = "Spanish",
            nativeName = "Español",
            rightToLeft = false,
            qualifierFolder = "values-es",
        ),
        LocaleDescriptor(
            code = "pt",
            englishName = "Portuguese",
            nativeName = "Português",
            rightToLeft = false,
            qualifierFolder = "values-pt",
        ),
        LocaleDescriptor(
            code = "fr",
            englishName = "French",
            nativeName = "Français",
            rightToLeft = false,
            qualifierFolder = "values-fr",
        ),
        LocaleDescriptor(
            code = "de",
            englishName = "German",
            nativeName = "Deutsch",
            rightToLeft = false,
            qualifierFolder = "values-de",
        ),
        LocaleDescriptor(
            code = "it",
            englishName = "Italian",
            nativeName = "Italiano",
            rightToLeft = false,
            qualifierFolder = "values-it",
        ),
        LocaleDescriptor(
            code = "nl",
            englishName = "Dutch",
            nativeName = "Nederlands",
            rightToLeft = false,
            qualifierFolder = "values-nl",
        ),
        LocaleDescriptor(
            code = "pl",
            englishName = "Polish",
            nativeName = "Polski",
            rightToLeft = false,
            qualifierFolder = "values-pl",
        ),
        LocaleDescriptor(
            code = "ru",
            englishName = "Russian",
            nativeName = "Русский",
            rightToLeft = false,
            qualifierFolder = "values-ru",
        ),
        LocaleDescriptor(
            code = "uk",
            englishName = "Ukrainian",
            nativeName = "Українська",
            rightToLeft = false,
            qualifierFolder = "values-uk",
        ),
        LocaleDescriptor(
            code = "tr",
            englishName = "Turkish",
            nativeName = "Türkçe",
            rightToLeft = false,
            qualifierFolder = "values-tr",
        ),
        LocaleDescriptor(
            code = "ar",
            englishName = "Arabic",
            nativeName = "العربية",
            rightToLeft = true,
            qualifierFolder = "values-ar",
        ),
        LocaleDescriptor(
            code = "he",
            englishName = "Hebrew",
            nativeName = "עברית",
            rightToLeft = true,
            qualifierFolder = "values-he",
        ),
        LocaleDescriptor(
            code = "fa",
            englishName = "Persian",
            nativeName = "فارسی",
            rightToLeft = true,
            qualifierFolder = "values-fa",
        ),
        LocaleDescriptor(
            code = "ur",
            englishName = "Urdu",
            nativeName = "اردو",
            rightToLeft = true,
            qualifierFolder = "values-ur",
        ),
        LocaleDescriptor(
            code = "hi",
            englishName = "Hindi",
            nativeName = "हिन्दी",
            rightToLeft = false,
            qualifierFolder = "values-hi",
        ),
        LocaleDescriptor(
            code = "bn",
            englishName = "Bengali",
            nativeName = "বাংলা",
            rightToLeft = false,
            qualifierFolder = "values-bn",
        ),
        LocaleDescriptor(
            code = "ta",
            englishName = "Tamil",
            nativeName = "தமிழ்",
            rightToLeft = false,
            qualifierFolder = "values-ta",
        ),
        LocaleDescriptor(
            code = "te",
            englishName = "Telugu",
            nativeName = "తెలుగు",
            rightToLeft = false,
            qualifierFolder = "values-te",
        ),
        LocaleDescriptor(
            code = "mr",
            englishName = "Marathi",
            nativeName = "मराठी",
            rightToLeft = false,
            qualifierFolder = "values-mr",
        ),
        LocaleDescriptor(
            code = "gu",
            englishName = "Gujarati",
            nativeName = "ગુજરાતી",
            rightToLeft = false,
            qualifierFolder = "values-gu",
        ),
        LocaleDescriptor(
            code = "kn",
            englishName = "Kannada",
            nativeName = "ಕನ್ನಡ",
            rightToLeft = false,
            qualifierFolder = "values-kn",
        ),
        LocaleDescriptor(
            code = "ml",
            englishName = "Malayalam",
            nativeName = "മലയാളം",
            rightToLeft = false,
            qualifierFolder = "values-ml",
        ),
        LocaleDescriptor(
            code = "pa",
            englishName = "Punjabi",
            nativeName = "ਪੰਜਾਬੀ",
            rightToLeft = false,
            qualifierFolder = "values-pa",
        ),
        LocaleDescriptor(
            code = "ja",
            englishName = "Japanese",
            nativeName = "日本語",
            rightToLeft = false,
            qualifierFolder = "values-ja",
        ),
        LocaleDescriptor(
            code = "ko",
            englishName = "Korean",
            nativeName = "한국어",
            rightToLeft = false,
            qualifierFolder = "values-ko",
        ),
        LocaleDescriptor(
            code = "zh",
            englishName = "Chinese",
            nativeName = "中文",
            rightToLeft = false,
            qualifierFolder = "values-zh",
        ),
        LocaleDescriptor(
            code = "vi",
            englishName = "Vietnamese",
            nativeName = "Tiếng Việt",
            rightToLeft = false,
            qualifierFolder = "values-vi",
        ),
        LocaleDescriptor(
            code = "th",
            englishName = "Thai",
            nativeName = "ไทย",
            rightToLeft = false,
            qualifierFolder = "values-th",
        ),
        LocaleDescriptor(
            code = "id",
            englishName = "Indonesian",
            nativeName = "Bahasa Indonesia",
            rightToLeft = false,
            qualifierFolder = "values-id",
        ),
        LocaleDescriptor(
            code = "ms",
            englishName = "Malay",
            nativeName = "Bahasa Melayu",
            rightToLeft = false,
            qualifierFolder = "values-ms",
        ),
        LocaleDescriptor(
            code = "fil",
            englishName = "Filipino",
            nativeName = "Filipino",
            rightToLeft = false,
            qualifierFolder = "values-fil",
        ),
        LocaleDescriptor(
            code = "sv",
            englishName = "Swedish",
            nativeName = "Svenska",
            rightToLeft = false,
            qualifierFolder = "values-sv",
        ),
        LocaleDescriptor(
            code = "da",
            englishName = "Danish",
            nativeName = "Dansk",
            rightToLeft = false,
            qualifierFolder = "values-da",
        ),
    )
}

/** Locales recognised in resource qualifiers (chunk B, 34 entries). */
public object LocaleChunkB {
    /** Entries in chunk B. */
    public val entries: List<LocaleDescriptor> = listOf(
        LocaleDescriptor(
            code = "no",
            englishName = "Norwegian",
            nativeName = "Norsk",
            rightToLeft = false,
            qualifierFolder = "values-no",
        ),
        LocaleDescriptor(
            code = "fi",
            englishName = "Finnish",
            nativeName = "Suomi",
            rightToLeft = false,
            qualifierFolder = "values-fi",
        ),
        LocaleDescriptor(
            code = "cs",
            englishName = "Czech",
            nativeName = "Čeština",
            rightToLeft = false,
            qualifierFolder = "values-cs",
        ),
        LocaleDescriptor(
            code = "sk",
            englishName = "Slovak",
            nativeName = "Slovenčina",
            rightToLeft = false,
            qualifierFolder = "values-sk",
        ),
        LocaleDescriptor(
            code = "hu",
            englishName = "Hungarian",
            nativeName = "Magyar",
            rightToLeft = false,
            qualifierFolder = "values-hu",
        ),
        LocaleDescriptor(
            code = "ro",
            englishName = "Romanian",
            nativeName = "Română",
            rightToLeft = false,
            qualifierFolder = "values-ro",
        ),
        LocaleDescriptor(
            code = "bg",
            englishName = "Bulgarian",
            nativeName = "Български",
            rightToLeft = false,
            qualifierFolder = "values-bg",
        ),
        LocaleDescriptor(
            code = "hr",
            englishName = "Croatian",
            nativeName = "Hrvatski",
            rightToLeft = false,
            qualifierFolder = "values-hr",
        ),
        LocaleDescriptor(
            code = "sr",
            englishName = "Serbian",
            nativeName = "Српски",
            rightToLeft = false,
            qualifierFolder = "values-sr",
        ),
        LocaleDescriptor(
            code = "sl",
            englishName = "Slovenian",
            nativeName = "Slovenščina",
            rightToLeft = false,
            qualifierFolder = "values-sl",
        ),
        LocaleDescriptor(
            code = "el",
            englishName = "Greek",
            nativeName = "Ελληνικά",
            rightToLeft = false,
            qualifierFolder = "values-el",
        ),
        LocaleDescriptor(
            code = "ca",
            englishName = "Catalan",
            nativeName = "Català",
            rightToLeft = false,
            qualifierFolder = "values-ca",
        ),
        LocaleDescriptor(
            code = "eu",
            englishName = "Basque",
            nativeName = "Euskara",
            rightToLeft = false,
            qualifierFolder = "values-eu",
        ),
        LocaleDescriptor(
            code = "gl",
            englishName = "Galician",
            nativeName = "Galego",
            rightToLeft = false,
            qualifierFolder = "values-gl",
        ),
        LocaleDescriptor(
            code = "lt",
            englishName = "Lithuanian",
            nativeName = "Lietuvių",
            rightToLeft = false,
            qualifierFolder = "values-lt",
        ),
        LocaleDescriptor(
            code = "lv",
            englishName = "Latvian",
            nativeName = "Latviešu",
            rightToLeft = false,
            qualifierFolder = "values-lv",
        ),
        LocaleDescriptor(
            code = "et",
            englishName = "Estonian",
            nativeName = "Eesti",
            rightToLeft = false,
            qualifierFolder = "values-et",
        ),
        LocaleDescriptor(
            code = "is",
            englishName = "Icelandic",
            nativeName = "Íslenska",
            rightToLeft = false,
            qualifierFolder = "values-is",
        ),
        LocaleDescriptor(
            code = "ga",
            englishName = "Irish",
            nativeName = "Gaeilge",
            rightToLeft = false,
            qualifierFolder = "values-ga",
        ),
        LocaleDescriptor(
            code = "cy",
            englishName = "Welsh",
            nativeName = "Cymraeg",
            rightToLeft = false,
            qualifierFolder = "values-cy",
        ),
        LocaleDescriptor(
            code = "sw",
            englishName = "Swahili",
            nativeName = "Kiswahili",
            rightToLeft = false,
            qualifierFolder = "values-sw",
        ),
        LocaleDescriptor(
            code = "am",
            englishName = "Amharic",
            nativeName = "አማርኛ",
            rightToLeft = false,
            qualifierFolder = "values-am",
        ),
        LocaleDescriptor(
            code = "my",
            englishName = "Burmese",
            nativeName = "မြန်မာ",
            rightToLeft = false,
            qualifierFolder = "values-my",
        ),
        LocaleDescriptor(
            code = "km",
            englishName = "Khmer",
            nativeName = "ខ្មែរ",
            rightToLeft = false,
            qualifierFolder = "values-km",
        ),
        LocaleDescriptor(
            code = "lo",
            englishName = "Lao",
            nativeName = "ລາວ",
            rightToLeft = false,
            qualifierFolder = "values-lo",
        ),
        LocaleDescriptor(
            code = "ne",
            englishName = "Nepali",
            nativeName = "नेपाली",
            rightToLeft = false,
            qualifierFolder = "values-ne",
        ),
        LocaleDescriptor(
            code = "si",
            englishName = "Sinhala",
            nativeName = "සිංහල",
            rightToLeft = false,
            qualifierFolder = "values-si",
        ),
        LocaleDescriptor(
            code = "ka",
            englishName = "Georgian",
            nativeName = "ქართული",
            rightToLeft = false,
            qualifierFolder = "values-ka",
        ),
        LocaleDescriptor(
            code = "hy",
            englishName = "Armenian",
            nativeName = "Հայերեն",
            rightToLeft = false,
            qualifierFolder = "values-hy",
        ),
        LocaleDescriptor(
            code = "az",
            englishName = "Azerbaijani",
            nativeName = "Azərbaycan",
            rightToLeft = false,
            qualifierFolder = "values-az",
        ),
        LocaleDescriptor(
            code = "kk",
            englishName = "Kazakh",
            nativeName = "Қазақша",
            rightToLeft = false,
            qualifierFolder = "values-kk",
        ),
        LocaleDescriptor(
            code = "uz",
            englishName = "Uzbek",
            nativeName = "O'zbek",
            rightToLeft = false,
            qualifierFolder = "values-uz",
        ),
        LocaleDescriptor(
            code = "mn",
            englishName = "Mongolian",
            nativeName = "Монгол",
            rightToLeft = false,
            qualifierFolder = "values-mn",
        ),
        LocaleDescriptor(
            code = "ps",
            englishName = "Pashto",
            nativeName = "پښتو",
            rightToLeft = true,
            qualifierFolder = "values-ps",
        ),
    )
}

/** Locales recognised in resource qualifiers: full catalog aggregated from 2 chunk(s). */
public object LocaleCatalog {
    /** Every catalog entry, in declaration order. */
    public val entries: List<LocaleDescriptor> = LocaleChunkA.entries + LocaleChunkB.entries

    /** Number of entries in the catalog. */
    public val size: Int get() = entries.size
}

/** Descriptor of a locale usable in resource qualifiers. */
public data class LocaleDescriptor(
    public val code: String,
    public val englishName: String,
    public val nativeName: String,
    public val rightToLeft: Boolean,
    public val qualifierFolder: String,
) {
    init {
        require(code.isNotBlank()) { "LocaleDescriptor.code must not be blank" }
    }
}

/** Lookups over the locale catalog. */
public object Locales {
    /** Descriptor by language code, or null. */
    public fun byCode(code: String): LocaleDescriptor? =
        LocaleCatalog.entries.firstOrNull { descriptor -> descriptor.code == code.lowercase() }

    /** True when [code] is a known right-to-left language. */
    public fun isRightToLeft(code: String): Boolean = byCode(code)?.rightToLeft ?: false

    /** Right-to-left locales in the catalog. */
    public fun rightToLeftLocales(): List<LocaleDescriptor> =
        LocaleCatalog.entries.filter { descriptor -> descriptor.rightToLeft }

    /** Locales whose English name starts with [prefix]. */
    public fun search(prefix: String, limit: Int = 50): List<LocaleDescriptor> {
        require(limit > 0) { "limit must be > 0" }
        return LocaleCatalog.entries
            .filter { descriptor ->
                descriptor.englishName.startsWith(prefix, ignoreCase = true) ||
                    descriptor.code.startsWith(prefix, ignoreCase = true)
            }
            .sortedBy { descriptor -> descriptor.englishName }
            .take(limit)
    }
}

/** Parsed dimension value such as `16dp`, `14sp`, or `50%`. */
public data class DimensionValue(public val amount: Double, public val unit: String) {
    /** True for density-independent units. */
    public val isDensityIndependent: Boolean get() = unit == "dp" || unit == "dip"

    /** True for scalable-pixel units. */
    public val isScalable: Boolean get() = unit == "sp"

    /** Convert to px given density and font scale. */
    public fun toPx(density: Double, fontScale: Double = 1.0): Double = when (unit) {
        "px" -> amount
        "dp", "dip" -> amount * density
        "sp" -> amount * density * fontScale
        "pt" -> amount * density * 160.0 / 72.0
        "in" -> amount * density * 160.0
        "mm" -> amount * density * 160.0 / 25.4
        else -> amount
    }

    /** Rendered dimension. */
    public fun render(): String {
        val number = if (amount == amount.toLong().toDouble()) amount.toLong().toString() else amount.toString()
        return "$number$unit"
    }

    /** Companion parser. */
    public companion object {
        private val UNITS = listOf("dip", "dp", "sp", "px", "pt", "in", "mm", "%")

        /** Parse a dimension, or null when malformed. */
        public fun parse(text: String): DimensionValue? {
            val trimmed = text.trim().lowercase()
            val unit = UNITS.firstOrNull { candidate -> trimmed.endsWith(candidate) } ?: return null
            val amount = trimmed.dropLast(unit.length).toDoubleOrNull() ?: return null
            return DimensionValue(amount, unit)
        }
    }
}

/** Parsed color value in ARGB form. */
public data class ColorValue(public val argb: Long) {
    /** Alpha channel 0-255. */
    public val alpha: Int get() = ((argb shr 24) and 0xFF).toInt()

    /** Red channel 0-255. */
    public val red: Int get() = ((argb shr 16) and 0xFF).toInt()

    /** Green channel 0-255. */
    public val green: Int get() = ((argb shr 8) and 0xFF).toInt()

    /** Blue channel 0-255. */
    public val blue: Int get() = (argb and 0xFF).toInt()

    /** Relative luminance in `[0, 1]` (sRGB coefficients). */
    public fun luminance(): Double = (0.2126 * red + 0.7152 * green + 0.0722 * blue) / 255.0

    /** True when dark text reads better on this color. */
    public fun prefersDarkText(): Boolean = luminance() > 0.5

    /** Contrast ratio against [other], in `[1, 21]`. */
    public fun contrastRatio(other: ColorValue): Double {
        val first = luminance() + 0.05
        val second = other.luminance() + 0.05
        return if (first >= second) first / second else second / first
    }

    /** Hex rendering `#AARRGGBB`. */
    public fun toHex(): String = "#" + argb.toString(16).uppercase().padStart(8, '0')

    /** Companion parser. */
    public companion object {
        /** Parse `#RGB`, `#RRGGBB`, or `#AARRGGBB`; null when malformed. */
        public fun parse(text: String): ColorValue? {
            val hex = text.trim().removePrefix("#")
            val isHexDigit = { ch: Char -> ch in '0'..'9' || ch in 'a'..'f' || ch in 'A'..'F' }
            if (hex.isEmpty() || hex.any { ch -> !isHexDigit(ch) }) return null
            val value = hex.toLongOrNull(16) ?: return null
            return when (hex.length) {
                3 -> {
                    val r = (value shr 8) and 0xF
                    val g = (value shr 4) and 0xF
                    val b = value and 0xF
                    ColorValue(0xFF000000L or (r * 17 shl 16) or (g * 17 shl 8) or (b * 17))
                }
                6 -> ColorValue(0xFF000000L or value)
                8 -> ColorValue(value)
                else -> null
            }
        }
    }
}
