package dev.rota.preview.engine.resources

/**
 * Resource qualifiers and Android-style best-match selection (proposal 3).
 *
 * This mirrors the algorithm documented for Android resource resolution:
 * first eliminate every variant that contradicts the device configuration
 * (density is the documented exception: it never eliminates), then walk the
 * qualifier precedence list from highest to lowest and, at each step, keep
 * only the variants that specify that qualifier with the best value. The
 * precedence order is the one from the Android documentation, restricted to
 * the qualifiers a preview can know: locale, layout direction, smallest
 * width, available width/height, screen size, aspect, orientation, UI mode
 * (night), density, touch, keyboard and platform version.
 */

public enum class Orientation { PORTRAIT, LANDSCAPE }

public enum class LayoutDirection { LTR, RTL }

public enum class UiMode { NORMAL, CAR, DESK, TELEVISION, APPLIANCE, WATCH, VR_HEADSET }

public enum class ScreenSize { SMALL, NORMAL, LARGE, XLARGE }

public enum class Aspect { LONG, NOT_LONG }

public enum class TouchType { NOTOUCH, STYLUS, FINGER }

public enum class KeyboardType { NOKEYS, QWERTY, TWELVE_KEY }

public enum class KeysHidden { HIDDEN, EXPOSED, SOFT }

public enum class NavHidden { HIDDEN, EXPOSED }

public enum class DensityBucket(public val dpi: Int) {
    LDPI(120),
    MDPI(160),
    TVDPI(213),
    HDPI(240),
    XHDPI(320),
    XXHDPI(480),
    XXXHDPI(640),
    NODPI(0),
    ANYDPI(-1),
    ;

    public companion object {
        public fun fromQualifier(token: String): DensityBucket? =
            entries.firstOrNull { it.name.equals(token, ignoreCase = true) }

        /** Nearest standard bucket at or above [dpi], as AAPT buckets densities. */
        public fun bucketFor(dpi: Int): DensityBucket =
            entries.filter { it.dpi > 0 }.minByOrNull { kotlin.math.abs(it.dpi - dpi) } ?: MDPI
    }
}

/** A BCP-47-ish locale: language, optional script and region. */
public data class ResLocale(
    public val language: String,
    public val region: String? = null,
    public val script: String? = null,
) {
    public val isRtl: Boolean get() = language in RTL_LANGUAGES

    override fun toString(): String =
        listOfNotNull(language, script, region).joinToString("-")

    public companion object {
        private val RTL_LANGUAGES = setOf("ar", "fa", "he", "iw", "ur", "yi", "ps", "sd", "ug", "dv")

        /** Parses `es`, `es-rAR`, `b+es+419`, `zh-Hans-CN` and `en_US` forms. */
        public fun parse(raw: String): ResLocale? {
            val cleaned = raw.trim().replace('_', '-')
            if (cleaned.isEmpty()) return null
            val parts = if (cleaned.startsWith("b+")) {
                cleaned.drop(2).split('+')
            } else {
                cleaned.split('-')
            }.filter { it.isNotEmpty() }
            if (parts.isEmpty() || parts[0].length !in 2..3 || !parts[0].all { it.isLetter() }) return null
            var region: String? = null
            var script: String? = null
            for (part in parts.drop(1)) {
                when {
                    part.length == 4 && part.all { it.isLetter() } -> script = part.lowercase()
                        .replaceFirstChar { it.uppercase() }
                    part.startsWith("r") && part.length == 3 -> region = part.drop(1).uppercase()
                    part.length == 2 || (part.length == 3 && part.all { it.isDigit() }) ->
                        region = part.uppercase()
                    else -> return null
                }
            }
            return ResLocale(parts[0].lowercase(), region, script)
        }
    }
}

/** The device configuration a preview renders for. */
public data class DeviceConfig(
    public val locale: ResLocale = ResLocale("en"),
    public val night: Boolean = false,
    public val densityDpi: Int = 420,
    public val fontScale: Float = 1.0f,
    public val widthDp: Int = 411,
    public val heightDp: Int = 891,
    public val orientation: Orientation = Orientation.PORTRAIT,
    public val uiMode: UiMode = UiMode.NORMAL,
    public val touch: TouchType = TouchType.FINGER,
    public val keyboard: KeyboardType = KeyboardType.NOKEYS,
    public val keysHidden: KeysHidden = KeysHidden.SOFT,
    public val navHidden: NavHidden = NavHidden.HIDDEN,
    public val sdkInt: Int = 35,
    public val layoutDirection: LayoutDirection? = null,
) {
    public val smallestWidthDp: Int get() = minOf(widthDp, heightDp)
    public val density: Float get() = densityDpi / 160f
    public val scaledDensity: Float get() = density * fontScale
    public val effectiveLayoutDirection: LayoutDirection
        get() = layoutDirection ?: if (locale.isRtl) LayoutDirection.RTL else LayoutDirection.LTR
    public val screenSize: ScreenSize
        get() = when {
            smallestWidthDp >= 720 -> ScreenSize.XLARGE
            smallestWidthDp >= 600 -> ScreenSize.LARGE
            smallestWidthDp >= 470 -> ScreenSize.NORMAL
            else -> ScreenSize.SMALL
        }
    public val aspect: Aspect
        get() = if (maxOf(widthDp, heightDp).toFloat() / smallestWidthDp >= 1.75f) {
            Aspect.LONG
        } else {
            Aspect.NOT_LONG
        }

    public fun withNight(value: Boolean): DeviceConfig = copy(night = value)

    public fun withLocale(value: ResLocale): DeviceConfig = copy(locale = value)

    public fun rotated(): DeviceConfig = copy(
        widthDp = heightDp,
        heightDp = widthDp,
        orientation = if (orientation == Orientation.PORTRAIT) {
            Orientation.LANDSCAPE
        } else {
            Orientation.PORTRAIT
        },
    )
}

/**
 * One qualifier set, e.g. the `-es-rAR-night-sw600dp-land-xhdpi` suffix of a
 * `values-...` / `drawable-...` folder. Null fields mean "not specified".
 */
public data class QualifierSet(
    public val locale: ResLocale? = null,
    public val layoutDirection: LayoutDirection? = null,
    public val smallestWidthDp: Int? = null,
    public val availableWidthDp: Int? = null,
    public val availableHeightDp: Int? = null,
    public val screenSize: ScreenSize? = null,
    public val aspect: Aspect? = null,
    public val orientation: Orientation? = null,
    public val uiMode: UiMode? = null,
    public val night: Boolean? = null,
    public val density: DensityBucket? = null,
    public val densityDpi: Int? = null,
    public val touch: TouchType? = null,
    public val keyboard: KeyboardType? = null,
    public val keysHidden: KeysHidden? = null,
    public val navHidden: NavHidden? = null,
    public val version: Int? = null,
) {
    public val isDefault: Boolean get() = this == QualifierSet()

    public fun folderSuffix(): String {
        val parts = mutableListOf<String>()
        locale?.let { loc ->
            parts += loc.language
            loc.script?.let { parts += it }
            loc.region?.let { parts += "r$it" }
        }
        layoutDirection?.let { parts += if (it == LayoutDirection.RTL) "ldrtl" else "ldltr" }
        smallestWidthDp?.let { parts += "sw${it}dp" }
        availableWidthDp?.let { parts += "w${it}dp" }
        availableHeightDp?.let { parts += "h${it}dp" }
        screenSize?.let { parts += it.name.lowercase() }
        aspect?.let { parts += if (it == Aspect.LONG) "long" else "notlong" }
        orientation?.let { parts += if (it == Orientation.LANDSCAPE) "land" else "port" }
        uiMode?.let { if (it != UiMode.NORMAL) parts += it.name.lowercase() }
        night?.let { parts += if (it) "night" else "notnight" }
        density?.let { parts += it.name.lowercase() }
        densityDpi?.let { parts += "${it}dpi" }
        touch?.let { parts += it.name.lowercase() }
        keyboard?.let { parts += it.name.lowercase() }
        keysHidden?.let { parts += "keys${it.name.lowercase()}" }
        navHidden?.let { parts += "nav${it.name.lowercase()}" }
        version?.let { parts += "v$it" }
        return parts.joinToString("-")
    }

    public companion object {
        public val DEFAULT: QualifierSet = QualifierSet()

        /**
         * Parses a folder name or suffix: `values-es-night`, `drawable-xhdpi`,
         * `layout-sw600dp-land`, or a bare suffix `es-night`. Unknown tokens
         * are collected in [QualifierParseResult.unknown] instead of failing,
         * mirroring AAPT2 warnings for unrecognized qualifiers.
         */
        public fun parse(folderOrSuffix: String): QualifierParseResult {
            var suffix = folderOrSuffix.trim()
            val knownBases = listOf(
                "values", "drawable", "layout", "mipmap", "color", "anim", "animator",
                "menu", "xml", "raw", "font", "navigation", "transition", "interpolator",
            )
            for (base in knownBases) {
                if (suffix == base) {
                    suffix = ""
                    break
                }
                if (suffix.startsWith("$base-")) {
                    suffix = suffix.drop(base.length + 1)
                    break
                }
            }
            if (suffix.isEmpty()) return QualifierParseResult(DEFAULT, emptyList())
            val tokens = suffix.split('-').filter { it.isNotEmpty() }
            val builder = QualifierBuilder()
            val unknown = mutableListOf<String>()
            var index = 0
            while (index < tokens.size) {
                val consumed = builder.consume(tokens, index)
                if (consumed == 0) {
                    unknown += tokens[index]
                    index++
                } else {
                    index += consumed
                }
            }
            return QualifierParseResult(builder.build(), unknown)
        }
    }
}

public data class QualifierParseResult(
    public val qualifiers: QualifierSet,
    public val unknown: List<String>,
)

/** Mutable accumulator so [QualifierSet.parse] stays a small dispatch loop. */
private class QualifierBuilder {
    private var locale: ResLocale? = null
    private var layoutDirection: LayoutDirection? = null
    private var smallestWidthDp: Int? = null
    private var availableWidthDp: Int? = null
    private var availableHeightDp: Int? = null
    private var screenSize: ScreenSize? = null
    private var aspect: Aspect? = null
    private var orientation: Orientation? = null
    private var uiMode: UiMode? = null
    private var night: Boolean? = null
    private var density: DensityBucket? = null
    private var densityDpi: Int? = null
    private var touch: TouchType? = null
    private var keyboard: KeyboardType? = null
    private var keysHidden: KeysHidden? = null
    private var navHidden: NavHidden? = null
    private var version: Int? = null

    /** Returns tokens consumed, 0 when [tokens] at [index] is not a qualifier. */
    fun consume(tokens: List<String>, index: Int): Int {
        val token = tokens[index].lowercase()
        return consumeSized(token) ?: consumeNamed(token) ?: consumeLocale(tokens, index)
    }

    private fun consumeSized(token: String): Int? {
        val sw = Regex("""sw(\d+)dp""").matchEntire(token)
        if (sw != null) {
            smallestWidthDp = sw.groupValues[1].toInt()
            return 1
        }
        val w = Regex("""w(\d+)dp""").matchEntire(token)
        if (w != null) {
            availableWidthDp = w.groupValues[1].toInt()
            return 1
        }
        val h = Regex("""h(\d+)dp""").matchEntire(token)
        if (h != null) {
            availableHeightDp = h.groupValues[1].toInt()
            return 1
        }
        val dpi = Regex("""(\d+)dpi""").matchEntire(token)
        if (dpi != null) {
            densityDpi = dpi.groupValues[1].toInt()
            return 1
        }
        val v = Regex("""v(\d+)""").matchEntire(token)
        if (v != null) {
            version = v.groupValues[1].toInt()
            return 1
        }
        return null
    }

    private fun consumeNamed(token: String): Int? {
        when (token) {
            "ldrtl" -> layoutDirection = LayoutDirection.RTL
            "ldltr" -> layoutDirection = LayoutDirection.LTR
            "small" -> screenSize = ScreenSize.SMALL
            "normal" -> screenSize = ScreenSize.NORMAL
            "large" -> screenSize = ScreenSize.LARGE
            "xlarge" -> screenSize = ScreenSize.XLARGE
            "long" -> aspect = Aspect.LONG
            "notlong" -> aspect = Aspect.NOT_LONG
            "port" -> orientation = Orientation.PORTRAIT
            "land" -> orientation = Orientation.LANDSCAPE
            "car" -> uiMode = UiMode.CAR
            "desk" -> uiMode = UiMode.DESK
            "television" -> uiMode = UiMode.TELEVISION
            "appliance" -> uiMode = UiMode.APPLIANCE
            "watch" -> uiMode = UiMode.WATCH
            "vrheadset" -> uiMode = UiMode.VR_HEADSET
            "night" -> night = true
            "notnight" -> night = false
            "notouch" -> touch = TouchType.NOTOUCH
            "stylus" -> touch = TouchType.STYLUS
            "finger" -> touch = TouchType.FINGER
            "nokeys" -> keyboard = KeyboardType.NOKEYS
            "qwerty" -> keyboard = KeyboardType.QWERTY
            "12key" -> keyboard = KeyboardType.TWELVE_KEY
            "keyshidden" -> keysHidden = KeysHidden.HIDDEN
            "keysexposed" -> keysHidden = KeysHidden.EXPOSED
            "keyssoft" -> keysHidden = KeysHidden.SOFT
            "navhidden" -> navHidden = NavHidden.HIDDEN
            "navexposed" -> navHidden = NavHidden.EXPOSED
            else -> {
                val bucket = DensityBucket.fromQualifier(token)
                if (bucket == null) return null
                density = bucket
            }
        }
        return 1
    }

    private fun consumeLocale(tokens: List<String>, index: Int): Int {
        val token = tokens[index]
        if (token.startsWith("b+")) {
            val parsed = ResLocale.parse(token)
            if (parsed == null) return 0
            locale = parsed
            return 1
        }
        val knownThreeLetter = token.lowercase() in setOf("fil", "haw", "yue", "cmn", "nan")
        if (!token.all { it.isLetter() } || (token.length != 2 && !knownThreeLetter)) return 0
        var consumed = 1
        var region: String? = null
        var script: String? = null
        val next = tokens.getOrNull(index + 1)
        if (next != null && next.length == 4 && next.all { it.isLetter() }) {
            script = next.lowercase().replaceFirstChar { it.uppercase() }
            consumed++
        }
        val afterScript = tokens.getOrNull(index + consumed)
        if (afterScript != null && afterScript.startsWith("r") && afterScript.length == 3) {
            region = afterScript.drop(1).uppercase()
            consumed++
        }
        locale = ResLocale(token.lowercase(), region, script)
        return consumed
    }

    fun build(): QualifierSet = QualifierSet(
        locale = locale,
        layoutDirection = layoutDirection,
        smallestWidthDp = smallestWidthDp,
        availableWidthDp = availableWidthDp,
        availableHeightDp = availableHeightDp,
        screenSize = screenSize,
        aspect = aspect,
        orientation = orientation,
        uiMode = uiMode,
        night = night,
        density = density,
        densityDpi = densityDpi,
        touch = touch,
        keyboard = keyboard,
        keysHidden = keysHidden,
        navHidden = navHidden,
        version = version,
    )
}

/**
 * Android best-match selection over [candidates], each carrying its
 * [QualifierSet]. Returns null when every variant contradicts [config]
 * (the "resource not found" case AAPT2/Android would crash on at runtime).
 */
public object BestMatch {
    public fun <T> select(
        candidates: List<T>,
        config: DeviceConfig,
        qualifiersOf: (T) -> QualifierSet,
    ): T? {
        var pool = candidates.filter { !contradicts(qualifiersOf(it), config) }
        if (pool.isEmpty()) return null
        pool = localeStep(pool, config, qualifiersOf)
        pool = preferSpecified(pool, qualifiersOf) { it.layoutDirection != null }
        pool = largestAtMost(pool, qualifiersOf, { it.smallestWidthDp }, config.smallestWidthDp)
        pool = largestAtMost(pool, qualifiersOf, { it.availableWidthDp }, config.widthDp)
        pool = largestAtMost(pool, qualifiersOf, { it.availableHeightDp }, config.heightDp)
        pool = largestOrdinal(pool, qualifiersOf) { it.screenSize?.ordinal }
        pool = preferSpecified(pool, qualifiersOf) { it.aspect != null }
        pool = preferSpecified(pool, qualifiersOf) { it.orientation != null }
        pool = preferSpecified(pool, qualifiersOf) { it.uiMode != null }
        pool = preferSpecified(pool, qualifiersOf) { it.night != null }
        pool = densityStep(pool, config, qualifiersOf)
        pool = preferSpecified(pool, qualifiersOf) { it.touch != null }
        pool = preferSpecified(pool, qualifiersOf) { it.keyboard != null }
        pool = preferSpecified(pool, qualifiersOf) { it.keysHidden != null }
        pool = preferSpecified(pool, qualifiersOf) { it.navHidden != null }
        pool = largestAtMost(pool, qualifiersOf, { it.version }, config.sdkInt)
        return pool.firstOrNull()
    }

    /** True when [q] can never match [config] (density never contradicts). */
    public fun contradicts(q: QualifierSet, config: DeviceConfig): Boolean {
        if (q.locale != null && q.locale.language != config.locale.language) return true
        if (q.layoutDirection != null && q.layoutDirection != config.effectiveLayoutDirection) return true
        if (q.smallestWidthDp != null && q.smallestWidthDp > config.smallestWidthDp) return true
        if (q.availableWidthDp != null && q.availableWidthDp > config.widthDp) return true
        if (q.availableHeightDp != null && q.availableHeightDp > config.heightDp) return true
        if (q.screenSize != null && q.screenSize.ordinal > config.screenSize.ordinal) return true
        if (q.aspect != null && q.aspect != config.aspect) return true
        if (q.orientation != null && q.orientation != config.orientation) return true
        if (q.uiMode != null && q.uiMode != config.uiMode) return true
        if (q.night != null && q.night != config.night) return true
        if (q.touch != null && q.touch != config.touch) return true
        if (q.keyboard != null && q.keyboard != config.keyboard) return true
        if (q.keysHidden != null && q.keysHidden != config.keysHidden) return true
        if (q.navHidden != null && q.navHidden != config.navHidden) return true
        if (q.version != null && q.version > config.sdkInt) return true
        return false
    }

    private fun <T> preferSpecified(
        pool: List<T>,
        q: (T) -> QualifierSet,
        specified: (QualifierSet) -> Boolean,
    ): List<T> {
        val withQualifier = pool.filter { specified(q(it)) }
        return if (withQualifier.isEmpty()) pool else withQualifier
    }

    private fun <T> largestAtMost(
        pool: List<T>,
        q: (T) -> QualifierSet,
        valueOf: (QualifierSet) -> Int?,
        limit: Int,
    ): List<T> {
        val specified = pool.filter { valueOf(q(it)) != null }
        if (specified.isEmpty()) return pool
        val best = specified.mapNotNull { valueOf(q(it)) }.filter { it <= limit }.maxOrNull()
            ?: return specified
        return specified.filter { valueOf(q(it)) == best }
    }

    private fun <T> largestOrdinal(
        pool: List<T>,
        q: (T) -> QualifierSet,
        valueOf: (QualifierSet) -> Int?,
    ): List<T> {
        val specified = pool.filter { valueOf(q(it)) != null }
        if (specified.isEmpty()) return pool
        val best = specified.mapNotNull { valueOf(q(it)) }.maxOrNull() ?: return specified
        return specified.filter { valueOf(q(it)) == best }
    }

    /**
     * Locale is the highest precedence: an exact language+region match wins,
     * then language+script, then bare language. A variant for another region
     * of the same language still beats the default (Android keeps it: e.g.
     * `values-en-rGB` is used on an en-US device rather than `values/`).
     */
    private fun <T> localeStep(pool: List<T>, config: DeviceConfig, q: (T) -> QualifierSet): List<T> {
        val withLocale = pool.filter { q(it).locale != null }
        if (withLocale.isEmpty()) return pool
        fun score(candidate: T): Int {
            val loc = q(candidate).locale ?: return -1
            var points = 1
            if (loc.script != null && loc.script == config.locale.script) points += 2
            if (loc.region != null && loc.region == config.locale.region) points += 4
            if (loc.region == null && loc.script == null) points += 1
            return points
        }
        val best = withLocale.maxOf { score(it) }
        return withLocale.filter { score(it) == best }
    }

    /**
     * Density never eliminates; Android prefers the closest density at or
     * above the device density (scaling down looks better than up), then the
     * closest below. `nodpi`/`anydpi` count as an exact match.
     */
    private fun <T> densityStep(pool: List<T>, config: DeviceConfig, q: (T) -> QualifierSet): List<T> {
        fun dpiOf(candidate: T): Int? {
            val set = q(candidate)
            if (set.density == DensityBucket.NODPI || set.density == DensityBucket.ANYDPI) {
                return config.densityDpi
            }
            return set.densityDpi ?: set.density?.dpi?.takeIf { it > 0 }
        }
        val specified = pool.filter { dpiOf(it) != null }
        if (specified.isEmpty()) return pool
        val dpis = specified.mapNotNull { dpiOf(it) }.distinct()
        val best = dpis.filter { it >= config.densityDpi }.minOrNull()
            ?: dpis.maxOrNull()
            ?: return specified
        return specified.filter { dpiOf(it) == best }
    }
}
